package com.apptv.m92;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** خادم HTTP بسيط على المنفذ 8080 يستقبل أوامر الجوال. كل الطلبات تحتاج رمز الاقتران عدا /ping. */
public class ServerService extends Service {
    private static final int PORT = 8080;
    private static final String TAG = "TV_M92";
    public static volatile boolean running = false;
    private ServerSocket server;

    @Override public void onCreate() {
        super.onCreate();
        ensureChannel();
        Notification n = notif("TV M92 يعمل", "بانتظار أوامر الجوال");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(1, n);
        running = true;
        new Thread(() -> {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress(PORT));
                while (running) {
                    final Socket s = server.accept();
                    new Thread(() -> handle(s)).start();
                }
            } catch (Exception e) {
                if (running) Log.e(TAG, "server stopped", e);
            }
        }).start();
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

    @Override public void onDestroy() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        super.onDestroy();
    }

    // ================= الطلبات =================
    private void handle(Socket s) {
        try {
            s.setSoTimeout(20000);
            InputStream is = s.getInputStream();
            OutputStream os = s.getOutputStream();

            // قراءة الترويسة حتى سطر فارغ (حد أقصى 16KB)
            ByteArrayOutputStream h = new ByteArrayOutputStream();
            int st = 0, c;
            while ((c = is.read()) != -1 && h.size() < 16384) {
                h.write(c);
                if (st == 0 && c == '\r') st = 1;
                else if (st == 1 && c == '\n') st = 2;
                else if (st == 2 && c == '\r') st = 3;
                else if (st == 3 && c == '\n') break;
                else st = (c == '\r') ? 1 : 0;
            }
            String[] lines = new String(h.toByteArray(), "UTF-8").split("\r\n");
            String[] reqLine = lines.length > 0 ? lines[0].split(" ") : new String[0];
            if (reqLine.length < 2) { s.close(); return; }
            String target = reqLine[1];
            String path = target.contains("?") ? target.substring(0, target.indexOf('?')) : target;
            Map<String, String> q = parseQuery(target.contains("?") ? target.substring(target.indexOf('?') + 1) : "");
            Map<String, String> headers = new HashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon > 0) headers.put(lines[i].substring(0, colon).trim().toLowerCase(), lines[i].substring(colon + 1).trim());
            }

            if (path.equals("/ping")) {
                send(os, 200, "text/plain; charset=utf-8", ("TV_M92|" + deviceName()).getBytes("UTF-8"));
                s.close();
                return;
            }
            if (!Pin.check(this, headers.get("x-pin"))) {
                send(os, 401, "text/plain", "PIN".getBytes());
                s.close();
                return;
            }

            String resp = "OK";
            TvAccessibilityService acc = TvAccessibilityService.instance;
            switch (path) {
                case "/screenshot": {
                    byte[] frame = grabFrame();
                    if (frame != null) { send(os, 200, "image/jpeg", frame); s.close(); return; }
                    resp = TvAccessibilityService.instance == null ? "NO_ACCESS" : "WAIT";
                    break;
                }
                case "/play": {
                    File f = safe(q.get("path"));
                    if (!f.isFile()) { resp = "FAIL"; break; }
                    Intent i = new Intent(this, PlayerActivity.class).putExtra("path", f.getAbsolutePath());
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    launcher().startActivity(i);
                    break;
                }
                case "/icon": {
                    byte[] png = appIcon(q.get("pkg"));
                    if (png != null) { send(os, 200, "image/png", png); s.close(); return; }
                    send(os, 404, "text/plain", "none".getBytes()); s.close(); return;
                }
                case "/open": {
                    String u = q.get("url");
                    if (u != null) {
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        launcher().startActivity(i);
                        showNotif("رابط من الجوال", u);
                    }
                    break;
                }
                case "/upload": {
                    String fn = headers.get("x-filename");
                    String len = headers.get("content-length");
                    if (fn != null && len != null) {
                        fn = new File(URLDecoder.decode(fn, "UTF-8")).getName();
                        if (fn.isEmpty() || fn.startsWith(".")) fn = "file_" + System.currentTimeMillis();
                        saveFile(is, fn, Long.parseLong(len));
                    } else resp = "FAIL";
                    break;
                }
                case "/key": performKey(q.get("v")); break;
                case "/volume": setVolume(q.get("v")); break;
                case "/media": performMedia(q.get("v")); break;
                case "/type": resp = (acc != null && acc.typeText(q.get("v") == null ? "" : q.get("v"))) ? "OK" : "NO_FIELD"; break;
                case "/mouse": {
                    if (acc == null) { resp = "NO_ACCESS"; break; }
                    if (q.containsKey("show")) acc.showMouse("true".equals(q.get("show")));
                    else if (q.containsKey("click")) acc.clickMouse();
                    else if (q.containsKey("scroll")) acc.scroll(toInt(q.get("scroll")));
                    else if (q.containsKey("dx")) acc.moveMouse(toInt(q.get("dx")), toInt(q.get("dy")));
                    break;
                }
                case "/apps": resp = listApps(); break;
                case "/launch": resp = launchApp(q.get("pkg")) ? "OK" : "FAIL"; break;
                case "/list": resp = listFiles(q.get("path")); break;
                case "/delete": resp = deletePath(q.get("path")); break;
                case "/rename": resp = renamePath(q.get("from"), q.get("to")); break;
                default:
                    send(os, 404, "text/plain", "not found".getBytes()); s.close(); return;
            }
            send(os, 200, "text/plain; charset=utf-8", resp.getBytes("UTF-8"));
            s.close();
        } catch (Exception e) {
            Log.w(TAG, "request failed", e);
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private static Map<String, String> parseQuery(String qs) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String part : qs.split("&")) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            try {
                String k = URLDecoder.decode(eq < 0 ? part : part.substring(0, eq), "UTF-8");
                String v = eq < 0 ? "" : URLDecoder.decode(part.substring(eq + 1), "UTF-8");
                m.put(k, v);
            } catch (Exception ignored) {}
        }
        return m;
    }

    /** إطار الشاشة: من البث عالي السلاسة إن كان يعمل، وإلا لقطة فورية بدون موافقة عبر خدمة التحكم. */
    private byte[] grabFrame() throws InterruptedException {
        if (ScreenCaptureService.active && ScreenCaptureService.latestFrame != null) return ScreenCaptureService.latestFrame;
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (acc == null || !TvAccessibilityService.canCapture()) return ScreenCaptureService.latestFrame;
        long asked = System.currentTimeMillis();
        acc.requestFrame();
        for (int i = 0; i < 25 && TvAccessibilityService.shotTime < asked - 300; i++) Thread.sleep(30);
        return TvAccessibilityService.shot;
    }

    private static int toInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; } }

    private void send(OutputStream os, int code, String type, byte[] body) throws Exception {
        String status = code == 200 ? "OK" : code == 401 ? "Unauthorized" : "Not Found";
        os.write(("HTTP/1.1 " + code + " " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nConnection: close\r\n\r\n").getBytes());
        os.write(body);
        os.flush();
    }

    private static String deviceName() {
        String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
        String model = Build.MODEL == null ? "TV" : Build.MODEL;
        return model.toLowerCase().startsWith(m.toLowerCase()) ? model : (m + " " + model).trim();
    }

    /** خدمة إمكانية الوصول مستثناة من منع فتح التطبيقات من الخلفية، فنستخدمها إن توفرت. */
    private Context launcher() {
        return TvAccessibilityService.instance != null ? TvAccessibilityService.instance : this;
    }

    // ================= التحكم =================
    private void performKey(String code) {
        if (code == null) return;
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (acc != null) { acc.handleKey(code); return; }
        if (code.equals("HOME")) {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        }
    }

    private void setVolume(String action) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        int dir = "up".equals(action) ? AudioManager.ADJUST_RAISE
                : "down".equals(action) ? AudioManager.ADJUST_LOWER
                : "mute".equals(action) ? AudioManager.ADJUST_TOGGLE_MUTE : 0;
        if (dir != 0) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
    }

    private void performMedia(String action) {
        int key = "playpause".equals(action) ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                : "next".equals(action) ? KeyEvent.KEYCODE_MEDIA_NEXT
                : "prev".equals(action) ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : 0;
        if (key == 0) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    // ================= التطبيقات =================
    private String listApps() {
        PackageManager pm = getPackageManager();
        Map<String, String> apps = new HashMap<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || apps.containsKey(pkg)) continue;
                apps.put(pkg, String.valueOf(ri.loadLabel(pm)).replace("\n", " ").replace("|", " "));
            }
        }
        List<Map.Entry<String, String>> list = new ArrayList<>(apps.entrySet());
        Collections.sort(list, (a, b) -> a.getValue().compareToIgnoreCase(b.getValue()));
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : list) sb.append(e.getKey()).append('|').append(e.getValue()).append('\n');
        return sb.toString();
    }

    private boolean launchApp(String pkg) {
        if (pkg == null) return false;
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        launcher().startActivity(i);
        return true;
    }

    private byte[] appIcon(String pkg) {
        try {
            Drawable d = getPackageManager().getApplicationIcon(pkg);
            Bitmap bmp;
            if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
                bmp = Bitmap.createScaledBitmap(((BitmapDrawable) d).getBitmap(), 96, 96, true);
            } else {
                bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bmp);
                d.setBounds(0, 0, 96, 96);
                d.draw(cv);
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 100, bo);
            return bo.toByteArray();
        } catch (Exception e) { return null; }
    }

    // ================= الملفات (داخل التخزين فقط) =================
    /** يمنع الخروج من مجلد التخزين بـ ../ */
    private static File safe(String rel) throws Exception {
        File root = Environment.getExternalStorageDirectory().getCanonicalFile();
        File f = new File(root, rel == null ? "" : rel).getCanonicalFile();
        if (!f.getPath().equals(root.getPath()) && !f.getPath().startsWith(root.getPath() + File.separator))
            throw new SecurityException("outside storage");
        return f;
    }

    private String listFiles(String path) {
        try {
            File dir = safe(path);
            if (!dir.isDirectory()) return "";
            StringBuilder sb = new StringBuilder();
            File[] files = dir.listFiles();
            if (files != null) for (File f : files)
                sb.append(f.isDirectory() ? "D" : "F").append('|').append(f.getName()).append('\n');
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private String deletePath(String path) {
        try {
            File f = safe(path);
            if (f.equals(Environment.getExternalStorageDirectory().getCanonicalFile())) return "FAIL";
            return deleteRec(f) ? "OK" : "FAIL";
        } catch (Exception e) { return "FAIL"; }
    }

    private static boolean deleteRec(File f) {
        File[] kids = f.isDirectory() ? f.listFiles() : null;
        if (kids != null) for (File k : kids) deleteRec(k);
        return f.delete();
    }

    private String renamePath(String from, String to) {
        try { return safe(from).renameTo(safe(to)) ? "OK" : "FAIL"; } catch (Exception e) { return "FAIL"; }
    }

    private void saveFile(InputStream is, String fn, long len) throws Exception {
        // كل ملف يُحفظ تلقائياً في مجلده حسب نوعه
        String cat = Media.category(fn);
        File d = Media.folder(cat);
        if (!d.exists()) d.mkdirs();
        File out = new File(d, fn);
        if (out.exists()) {
            int dot = fn.lastIndexOf('.');
            String base = dot > 0 ? fn.substring(0, dot) : fn, ext = dot > 0 ? fn.substring(dot) : "";
            for (int n = 2; out.exists(); n++) out = new File(d, base + " (" + n + ")" + ext);
        }
        FileOutputStream fos = new FileOutputStream(out);
        byte[] b = new byte[64 * 1024];
        int r;
        while (len > 0 && (r = is.read(b, 0, (int) Math.min(b.length, len))) != -1) {
            fos.write(b, 0, r);
            len -= r;
        }
        fos.close();
        if (len > 0) { out.delete(); return; } // انقطع الإرسال
        Media.recordReceived(this, out);
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (acc != null && Pin.prefs(this).getBoolean("float_notice", true))
            acc.showToast("وصل ملف من الجوال", out.getName() + "  ·  " + Media.label(cat), Media.icon(cat));
        else showNotif("وصل ملف من الجوال", out.getName());
    }

    // ================= الإشعارات =================
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("tv", "TV M92", NotificationManager.IMPORTANCE_HIGH));
        }
    }

    private void showNotif(String t, String b) {
        ensureChannel();
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(2, notif(t, b));
    }

    private Notification notif(String t, String b) {
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "tv") : new Notification.Builder(this);
        return nb.setContentTitle(t).setContentText(b).setSmallIcon(R.drawable.ic_tv).build();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
