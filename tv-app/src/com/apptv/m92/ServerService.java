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
        main.post(updateLoop);
        AccGuard.start(this);
        Housekeeper.start(this);
        Relay.start(this);
        // البث عالي السلاسة "دائم التشغيل": إن فعّله المستخدم، نحاول بدأه تلقائياً بعد الإقلاع.
        // خدمة التحكم تضغط زر الموافقة تلقائياً. إن منع النظام فتح النافذة في الخلفية، يبقى عرض
        // الشاشة بدون موافقة (لقطات عبر خدمة التحكم) جاهزاً دائماً كبديل، أو تبدؤه بضغطة من الجوال.
        if (Pin.prefs(this).getBoolean("mirror_always", false))
            main.postDelayed(this::startMirror, 6_000);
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

    /**
     * بعض أنظمة تشغيل أجهزة التلفاز (غير Google TV الرسمي) تقتل الخدمات عند إزالة التطبيق من
     * قائمة المهام الأخيرة حتى وهي خدمة أمامية (foreground). هذا يعيد تشغيلها فوراً في تلك الحالة،
     * فلا تعتمد "عرض الشاشة" والتحكم على بقاء أحد فاتحاً لقائمة المهام أو عدم لمسها.
     */
    /** يبدأ البث عالي السلاسة عبر نافذة الموافقة الشفافة (تُؤكَّد تلقائياً بخدمة التحكم) */
    private void startMirror() {
        if (ScreenCaptureService.active) return;
        try {
            Intent i = new Intent(this, MirrorConsentActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) {}
    }

    @Override public void onTaskRemoved(Intent root) {
        super.onTaskRemoved(root);
        if (!Pin.prefs(this).getBoolean("autostart", true)) return;
        try {
            Intent restart = new Intent(getApplicationContext(), ServerService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) getApplicationContext().startForegroundService(restart);
            else getApplicationContext().startService(restart);
        } catch (Exception ignored) {}
    }

    /**
     * يعيد فتح منفذ الخادم فقط (من الجوال، عبر /server/restart)، بلا إيقاف التطبيق أو خدمة التحكم.
     * الطلب الحالي نفسه يُرسل رده بنجاح لأنه على اتصال منفصل عن منفذ الاستماع الذي يُستبدل هنا.
     */
    private synchronized void restartListener() {
        final ServerSocket old = server;
        try { if (old != null) old.close(); } catch (Exception ignored) {}
        new Thread(() -> {
            try {
                ServerSocket ns = new ServerSocket();
                ns.setReuseAddress(true);
                ns.bind(new InetSocketAddress(PORT));
                server = ns;
                while (running && server == ns) {
                    final Socket s = ns.accept();
                    new Thread(() -> handle(s)).start();
                }
            } catch (Exception e) {
                if (running && server != old) Log.w(TAG, "listener bounced", e);
            }
        }).start();
    }

    private final Runnable updateLoop = new Runnable() { public void run() {
        Updater.check(ServerService.this, (newer, err) -> {
            if (newer == null) return;
            Updater.notifyAvailable(ServerService.this, newer);
            TvAccessibilityService acc = TvAccessibilityService.instance;
            if (acc != null) acc.showToast("تحديث جديد متوفر", "الإصدار " + newer.name + " · افتح TV M92 للتحديث", R.drawable.ic_update);
        });
        main.postDelayed(this, 6 * 3600 * 1000L);
    }};

    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        Relay.stop();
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
            // موافقة الأجهزة الجديدة: كل جوال يحتاج إذناً على التلفاز مرة واحدة
            if (Devices.required(this)) {
                String dev = headers.get("x-device");
                if (dev == null || dev.isEmpty()) {
                    send(os, 403, "text/plain", "UPDATE_APP".getBytes());
                    s.close();
                    return;
                }
                if (!Devices.isApproved(this, dev)) {
                    String name = headers.get("x-device-name");
                    Devices.request(launcher(), dev, name == null ? "" : URLDecoder.decode(name, "UTF-8"));
                    send(os, 403, "text/plain", "APPROVAL".getBytes());
                    s.close();
                    return;
                }
            }

            if (path.equals("/audio")) { streamAudio(os, s); return; }

            String resp = "OK";
            TvAccessibilityService acc = TvAccessibilityService.instance;
            switch (path) {
                case "/screenshot": {
                    byte[] frame = grabFrame();
                    if (frame != null && "low".equals(q.get("q"))) frame = shrink(frame);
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
                // ---------- العرض على الشاشة بدون حفظ ----------
                case "/cast/text": {
                    final String t = q.get("v"); final float size = q.containsKey("size") ? toInt(q.get("size")) : 56;
                    final boolean b = "1".equals(q.get("board"));
                    onCast(v -> { v.setBoard(b); v.setText(t, size); });
                    if (acc != null) acc.resetCastAutoHide();
                    break;
                }
                case "/cast/draw": {
                    String[] pts = q.containsKey("p") ? q.get("p").split(";") : new String[0];
                    final float[] xy = new float[pts.length * 2];
                    int k = 0;
                    for (String pt : pts) {
                        int comma = pt.indexOf(',');
                        if (comma < 0) continue;
                        try { xy[k] = Float.parseFloat(pt.substring(0, comma)); xy[k + 1] = Float.parseFloat(pt.substring(comma + 1)); k += 2; } catch (Exception ignored) {}
                    }
                    final float[] use = java.util.Arrays.copyOf(xy, k);
                    int color = 0xFFFFFFFF;
                    try { color = 0xFF000000 | Integer.parseInt(q.get("c"), 16); } catch (Exception ignored) {}
                    final int col = color; final float width = q.containsKey("w") ? toInt(q.get("w")) : 6;
                    final boolean fresh = "1".equals(q.get("n"));
                    onCast(v -> v.addPoints(use, col, width, fresh));
                    if (acc != null) acc.resetCastAutoHide();
                    break;
                }
                case "/cast/undo": onCast(CastView::undo); break;
                case "/cast/clear": onCast(CastView::clear); break;
                case "/cast/board": { final boolean b = "1".equals(q.get("v")); onCast(v -> v.setBoard(b)); break; }
                case "/cast/close": closeCast(); break;
                case "/cast/media": {
                    String fn = headers.get("x-filename"), len = headers.get("content-length");
                    if (fn == null || len == null) { resp = "FAIL"; break; }
                    fn = new File(URLDecoder.decode(fn, "UTF-8")).getName();
                    File dir = new File(getCacheDir(), "cast");
                    File[] old = dir.listFiles();
                    if (old != null) for (File o : old) o.delete();
                    dir.mkdirs();
                    File tmp = new File(dir, fn.isEmpty() ? "cast.jpg" : fn);
                    receive(is, tmp, Long.parseLong(len));
                    if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.hideCast();
                    Intent i = new Intent(this, CastActivity.class).putExtra("media", tmp.getAbsolutePath());
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    launcher().startActivity(i);
                    break;
                }
                // ---------- مزايا ----------
                // ---------- الاتصال من خارج المنزل ----------
                case "/relay/setup": {
                    // الربط يتم من داخل المنزل فقط (ليس عبر الإنترنت)
                    if (s.getInetAddress().isLoopbackAddress() || q.get("url") == null) { resp = "FAIL"; break; }
                    resp = Relay.setup(this, q.get("url"));
                    break;
                }
                case "/relay/off":
                    if (s.getInetAddress().isLoopbackAddress()) { resp = "FAIL"; break; }
                    Relay.disable(this);
                    break;
                case "/timer": resp = setSleepTimer(toInt(q.get("min"))); break;
                case "/update": Updater.installHeadless(this); resp = "تأكد من نافذة التثبيت على التلفاز"; break;
                case "/theme":
                    Themes.set(this, toInt(q.get("v")));
                    if (q.containsKey("f")) Themes.setFrame(this, toInt(q.get("f")));
                    break;
                case "/info": resp = "version=" + Updater.currentName(this) + "\ntimer=" + timerLeftMin(); break;
                case "/home": {
                    // يفتح واجهة TV M92 (مفيد مع واجهات مثل urTV التي لا تعرض كل التطبيقات)
                    Intent i = new Intent(this, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    launcher().startActivity(i);
                    break;
                }
                case "/apps": resp = listApps(); break;
                case "/launch": resp = launchApp(q.get("pkg")) ? "OK" : "FAIL"; break;
                case "/appdelete": resp = deleteApp(q.get("pkg")) ? "OK" : "FAIL"; break;
                case "/list": resp = listFiles(q.get("path")); break;
                case "/delete": resp = deletePath(q.get("path")); break;
                case "/deleteall": deleteRec(Media.root()); Media.clearLog(this); resp = "OK"; break;
                case "/pin": resp = Pin.get(this); break; // جوال موثوق أصلاً فقط يصل هذه الطريق (نفس بوابة PIN+الموافقة)
                case "/devices": {
                    StringBuilder b = new StringBuilder();
                    for (String[] d : Devices.list(this)) b.append(d[0]).append('|').append(d[1]).append('\n');
                    resp = b.toString();
                    break;
                }
                case "/devices/remove": Devices.remove(this, q.get("id")); resp = "OK"; break;
                case "/approve/set": Pin.prefs(this).edit().putBoolean("approve_devices", "1".equals(q.get("on"))).apply(); resp = "OK"; break;
                case "/approve/get": resp = Devices.required(this) ? "1" : "0"; break;
                case "/server/restart": restartListener(); resp = "OK"; break;
                case "/install/status": resp = AppInstaller.lastStatus + "|" + AppInstaller.lastName; break;
                case "/cache/clean": resp = Housekeeper.runNow(); break;
                case "/cache/status": resp = Housekeeper.lastResult; break;
                case "/mirror/start": startMirror(); resp = "OK"; break;
                case "/mirror/stop":
                    Pin.prefs(this).edit().putBoolean("mirror_always", false).apply();
                    stopService(new Intent(this, ScreenCaptureService.class));
                    resp = "OK"; break;
                case "/mirror/auto":
                    if (q.get("on") != null) Pin.prefs(this).edit().putBoolean("mirror_always", "1".equals(q.get("on"))).apply();
                    if (Pin.prefs(this).getBoolean("mirror_always", false)) startMirror();
                    resp = (Pin.prefs(this).getBoolean("mirror_always", false) ? "1" : "0") + "|" + (ScreenCaptureService.active ? "1" : "0");
                    break;
                case "/mirror/status": resp = (Pin.prefs(this).getBoolean("mirror_always", false) ? "1" : "0") + "|" + (ScreenCaptureService.active ? "1" : "0"); break;
                case "/background": {
                    String fn = headers.get("x-filename"), len = headers.get("content-length");
                    if (fn == null || len == null) { resp = "FAIL"; break; }
                    receive(is, AppBackground.file(this), Long.parseLong(len));
                    AppBackground.reload(this);
                    break;
                }
                case "/background/clear": AppBackground.clear(this); break;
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

    /**
     * بث صوت التلفاز الحي (PCM خام) على اتصال واحد مفتوح باستمرار، بلا طول محتوى معروف مسبقاً.
     * يتوقف البث تلقائياً إذا أُغلق «بث عالي السلاسة» أو قطع الجوال الاتصال.
     */
    private void streamAudio(OutputStream os, Socket s) {
        try {
            if (!ScreenCaptureService.active || ScreenCaptureService.mic == null) {
                send(os, 404, "text/plain", "NO_AUDIO".getBytes());
                s.close();
                return;
            }
            os.write(("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n"
                + "X-Audio-Format: pcm_s16le," + ScreenCaptureService.AUDIO_RATE + ",2\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
            os.flush();
            byte[] buf = new byte[4096];
            while (ScreenCaptureService.active) {
                android.media.AudioRecord r = ScreenCaptureService.mic;
                if (r == null) break;
                int n = r.read(buf, 0, buf.length);
                if (n <= 0) continue;
                os.write(buf, 0, n);
            }
        } catch (Exception ignored) {
            // الجوال قطع الاتصال أو توقف البث؛ لا شيء يُفعل
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    // ================= العرض على الشاشة =================
    interface CastOp { void run(CastView v); }
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

    /** يجهّز لوحة العرض (فوق الشاشة عبر خدمة التحكم، أو شاشة سوداء احتياطاً) ثم ينفّذ العملية */
    private void onCast(final CastOp op) throws InterruptedException {
        if (CastView.current == null) {
            TvAccessibilityService acc = TvAccessibilityService.instance;
            if (acc != null && !CastActivity.isOpen()) acc.showCast();
            else {
                Intent i = new Intent(this, CastActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                launcher().startActivity(i);
            }
            for (int n = 0; n < 60 && CastView.current == null; n++) Thread.sleep(25);
        }
        final CastView v = CastView.current;
        if (v != null) main.post(() -> op.run(v));
    }

    private void closeCast() {
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (acc != null) acc.hideCast();
        CastActivity.closeAll();
    }

    private static void receive(InputStream is, File out, long len) throws Exception {
        FileOutputStream fos = new FileOutputStream(out);
        byte[] b = new byte[64 * 1024]; int r;
        while (len > 0 && (r = is.read(b, 0, (int) Math.min(b.length, len))) != -1) { fos.write(b, 0, r); len -= r; }
        fos.close();
    }

    // ================= مؤقت النوم =================
    private long sleepAt = 0;
    private final Runnable sleepNow = () -> {
        sleepAt = 0;
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (acc != null) acc.handleKey("SLEEP");
    };

    private String setSleepTimer(int minutes) {
        main.removeCallbacks(sleepNow);
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (minutes <= 0) {
            sleepAt = 0;
            if (acc != null) acc.showToast("تم إلغاء مؤقت النوم", "", R.drawable.ic_timer);
            return "OFF";
        }
        sleepAt = System.currentTimeMillis() + minutes * 60000L;
        main.postDelayed(sleepNow, minutes * 60000L);
        if (acc != null) acc.showToast("مؤقت النوم", "ستنطفئ الشاشة بعد " + minutes + " دقيقة", R.drawable.ic_timer);
        return "OK";
    }

    private int timerLeftMin() {
        return sleepAt == 0 ? 0 : (int) Math.max(1, (sleepAt - System.currentTimeMillis()) / 60000L);
    }

    /** نسخة أخف للعرض من خارج المنزل (توفير البيانات) */
    private static byte[] shrink(byte[] jpeg) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = 2;
            Bitmap b = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 45, bo);
            b.recycle();
            return bo.toByteArray();
        } catch (Throwable t) { return jpeg; }
    }

    private static int toInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; } }

    private void send(OutputStream os, int code, String type, byte[] body) throws Exception {
        String status = code == 200 ? "OK" : code == 401 ? "Unauthorized" : code == 403 ? "Forbidden" : "Not Found";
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

    /** يحذف تطبيقاً: يفتح نافذة الحذف القياسية في Android، ثم يضغط زرّ التأكيد تلقائياً عبر خدمة التحكم. */
    private boolean deleteApp(String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.equals(getPackageName())) return false;
        try {
            Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            launcher().startActivity(i);
        } catch (Exception e) { return false; }
        TvAccessibilityService acc = TvAccessibilityService.instance;
        if (acc != null) acc.confirmUninstallDialog();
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
        if (cat.equals(Media.APPS)) {
            // تثبيت تلقائي فور الوصول، بلا خطوات إضافية
            if (acc != null) acc.showToast("جاري تثبيت التطبيق", out.getName(), Media.icon(cat));
            AppInstaller.install(this, out);
            return;
        }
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
        return nb.setContentTitle(t).setContentText(b).setSmallIcon(R.drawable.stat_tv).build();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
