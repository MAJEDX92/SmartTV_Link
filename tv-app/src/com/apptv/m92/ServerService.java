package com.apptv.m92;
import android.app.*; import android.content.Context; import android.content.Intent; import android.media.AudioManager; import android.net.Uri; import android.os.Build; import android.os.Environment; import android.os.IBinder; import android.view.inputmethod.InputMethodManager;
import java.io.*; import java.net.*;
public class ServerService extends Service {
    private static final int PORT = 8080;
    @Override public void onCreate() {
        super.onCreate(); startForeground(1, createNotif("الخادم يعمل", "بانتظار الأوامر..."));
        new Thread(new Runnable() { public void run() {
            try { ServerSocket ss = new ServerSocket(PORT);
                while (true) { final Socket s = ss.accept(); new Thread(new Runnable() { public void run() { handle(s); } }).start(); }
            } catch (Exception e) {}
        } }).start();
    }
    private void handle(Socket s) {
        try {
            InputStream is = s.getInputStream(); OutputStream os = s.getOutputStream();
            ByteArrayOutputStream h = new ByteArrayOutputStream(); int st = 0, c;
            while ((c = is.read()) != -1) { h.write(c); if (st == 0 && c == '\r') st = 1; else if (st == 1 && c == '\n') st = 2; else if (st == 2 && c == '\r') st = 3; else if (st == 3 && c == '\n') break; else st = 0; }
            String[] lines = new String(h.toByteArray(), "UTF-8").split("\r\n");
            String req = lines.length > 0 ? lines[0] : ""; String resp = "OK";
            if (req.startsWith("GET /open?url=")) {
                String u = URLDecoder.decode(req.substring(14).split(" ")[0], "UTF-8");
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i);
                showNotif("رابط", u);
            } else if (req.startsWith("POST /upload")) {
                String fn = null; int len = 0;
                for (String l : lines) { if (l.startsWith("X-Filename: ")) fn = l.substring(12).trim(); if (l.startsWith("Content-Length: ")) len = Integer.parseInt(l.substring(16).trim()); }
                if (fn != null && len > 0) saveFile(is, fn, len);
            } else if (req.startsWith("GET /key?")) { performKey(URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8"));
            } else if (req.startsWith("GET /volume?")) { setVolume(URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8"));
            } else if (req.startsWith("GET /media?")) { performMedia(URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8"));
            } else if (req.startsWith("GET /type?")) { typeText(URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8"));
             } else if (req.startsWith("GET /mouse?")) {
                String q = req.split("mouse\\?")[1].split(" ")[0];
                if (q.contains("show=true")) showMouse(true);
                else if (q.contains("show=false")) showMouse(false);
                else {
                    int dx = Integer.parseInt(q.split(" } else if (req.startsWith("GET /mouse?")) {
                String q = req.split("\\?")[1].split(" ")[0];
                try {
                    if (q.contains("show=true")) { if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(true); }
                    else if (q.contains("show=false")) { if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(false); }
                    else if (q.contains("dx=")) {
                        int dx = Integer.parseInt(q.split("} else if (req.startsWith("GET /mouse")) { showMouse(true);")[0].replace("dx=", ""));
                        int dy = Integer.parseInt(q.split("} else if (req.startsWith("GET /mouse")) { showMouse(true);")[1].replace("dy=", ""));
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.moveMouse(dx, dy);
                    }
                } catch (Exception e) {}
            }")[0].replace("dx=", ""));
                    int dy = Integer.parseInt(q.split(" } else if (req.startsWith("GET /mouse?")) {
                String q = req.split("\\?")[1].split(" ")[0];
                try {
                    if (q.contains("show=true")) { if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(true); }
                    else if (q.contains("show=false")) { if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(false); }
                    else if (q.contains("dx=")) {
                        int dx = Integer.parseInt(q.split("} else if (req.startsWith("GET /mouse")) { showMouse(true);")[0].replace("dx=", ""));
                        int dy = Integer.parseInt(q.split("} else if (req.startsWith("GET /mouse")) { showMouse(true);")[1].replace("dy=", ""));
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.moveMouse(dx, dy);
                    }
                } catch (Exception e) {}
            }")[1].replace("dy=", ""));
                    if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.moveMouse(dx, dy);
                }
            } else if (req.startsWith("GET /list?")) { resp = listFiles(URLDecoder.decode(req.split("path=")[1].split(" ")[0], "UTF-8"));
            } else if (req.startsWith("GET /delete?")) { resp = handleDeleteFile(URLDecoder.decode(req.split("path=")[1].split(" ")[0], "UTF-8"));
            } else if (req.startsWith("GET /rename?")) { resp = renameFile(URLDecoder.decode(req.split("from=")[1].split("&")[0], "UTF-8"), URLDecoder.decode(req.split("to=")[1].split(" ")[0], "UTF-8")); }
            byte[] rb = resp.getBytes("UTF-8");
            os.write(("HTTP/1.1 200 OK\r\nContent-Length: " + rb.length + "\r\n\r\n").getBytes()); os.write(rb); os.flush(); s.close();
        } catch (Exception e) {}
    }
    private void performKey(String code) {
        if (code.equals("HOME")) { Intent i = new Intent(Intent.ACTION_MAIN); i.addCategory(Intent.CATEGORY_HOME); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); return; }
        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.handleKey(code);
    }
    private void setVolume(String action) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC), max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (action.equals("up")) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.min(cur + 1, max), 0);
        else if (action.equals("down")) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(cur - 1, 0), 0);
        else if (action.equals("mute")) am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
    }
    private void performMedia(String action) {
        int key = action.equals("playpause") ? 85 : action.equals("next") ? 87 : action.equals("prev") ? 88 : 0;
        if (key != 0) { Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON); i.putExtra(Intent.EXTRA_KEY_EVENT, new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key)); sendOrderedBroadcast(i, null); }
    }
    private void typeText(String text) {
        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.typeText(text);
    }
    private void showMouse(boolean show) {
        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(show);
    }
    // ... (بقية الدوال listFiles, handleDeleteFile, renameFile, saveFile, showNotif, createNotif كما هي)
    private String listFiles(String path) { try { File dir = new File(Environment.getExternalStorageDirectory(), path); if (!dir.exists() || !dir.isDirectory()) return ""; StringBuilder sb = new StringBuilder(); for (File f : dir.listFiles()) sb.append(f.isDirectory() ? "D" : "F").append("|").append(f.getName()).append("\n"); return sb.toString(); } catch (Exception e) { return ""; } }
    private String handleDeleteFile(String path) { try { return new File(Environment.getExternalStorageDirectory(), path).delete() ? "OK" : "FAIL"; } catch (Exception e) { return "FAIL"; } }
    private String renameFile(String from, String to) { try { return new File(Environment.getExternalStorageDirectory(), from).renameTo(new File(Environment.getExternalStorageDirectory(), to)) ? "OK" : "FAIL"; } catch (Exception e) { return "FAIL"; } }
    private void saveFile(InputStream is, String fn, int len) throws Exception {
        String f = fn.toLowerCase(); String dir = "Documents";
        if (f.endsWith(".jpg") || f.endsWith(".png")) dir = "Pictures"; else if (f.endsWith(".mp3")) dir = "Music"; else if (f.endsWith(".mp4")) dir = "Videos";
        File d = new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox/" + dir); if (!d.exists()) d.mkdirs();
        FileOutputStream fos = new FileOutputStream(new File(d, fn)); byte[] b = new byte[8192]; int r;
        while (len > 0 && (r = is.read(b, 0, Math.min(b.length, len))) != -1) { fos.write(b, 0, r); len -= r; }
        fos.close(); showNotif("ملف", fn);
    }
    private void showNotif(String t, String b) { NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE); if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(new NotificationChannel("tv", "TV", NotificationManager.IMPORTANCE_HIGH)); nm.notify(2, createNotif(t, b)); }
    private Notification createNotif(String t, String b) { Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "tv") : new Notification.Builder(this); return nb.setContentTitle(t).setContentText(b).setSmallIcon(android.R.drawable.ic_dialog_info).build(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
