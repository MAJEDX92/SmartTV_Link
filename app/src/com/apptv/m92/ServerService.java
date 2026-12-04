package com.apptv.m92;
import android.app.*; import android.content.Intent; import android.net.Uri; import android.os.Build; import android.os.Environment; import android.os.IBinder;
import java.io.*; import java.net.*; import java.util.*;
public class ServerService extends Service {
    private static final int PORT = 8080;
    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, createNotif("الخادم يعمل", "بانتظار الروابط..."));
        new Thread(() -> {
            try { ServerSocket ss = new ServerSocket(PORT);
                while (true) { Socket s = ss.accept(); new Thread(() -> handle(s)).start(); }
            } catch (Exception e) {}
        }).start();
    }
    private void handle(Socket s) {
        try {
            InputStream is = s.getInputStream(); OutputStream os = s.getOutputStream();
            ByteArrayOutputStream h = new ByteArrayOutputStream(); int st = 0, c;
            while ((c = is.read()) != -1) { h.write(c); if (st == 0 && c == '\r') st = 1; else if (st == 1 && c == '\n') st = 2; else if (st == 2 && c == '\r') st = 3; else if (st == 3 && c == '\n') break; else st = 0; }
            String[] lines = new String(h.toByteArray(), "UTF-8").split("\r\n"); String req = lines.length > 0 ? lines[0] : "";
            if (req.startsWith("GET /open?url=")) {
                String u = URLDecoder.decode(req.substring(14).split(" ")[0], "UTF-8");
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i);
                showNotif("تم استلام رابط", u); os.write("HTTP/1.1 200 OK\r\n\r\nOK".getBytes());
            } else if (req.startsWith("POST /upload")) {
                String fn = null; int len = 0;
                for (String l : lines) { if (l.startsWith("X-Filename: ")) fn = l.substring(12).trim(); if (l.startsWith("Content-Length: ")) len = Integer.parseInt(l.substring(16).trim()); }
                if (fn != null && len > 0) saveFile(is, fn, len); os.write("HTTP/1.1 200 OK\r\n\r\nOK".getBytes());
            } else { os.write("HTTP/1.1 404 Not Found\r\n\r\n".getBytes()); }
            os.flush(); s.close();
        } catch (Exception e) {}
    }
    private void saveFile(InputStream is, String fn, int len) throws Exception {
        String f = fn.toLowerCase(); String dir = "Documents";
        if (f.endsWith(".jpg") || f.endsWith(".png")) dir = "Pictures"; else if (f.endsWith(".mp3")) dir = "Music"; else if (f.endsWith(".mp4")) dir = "Videos";
        File d = new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox/" + dir); if (!d.exists()) d.mkdirs();
        FileOutputStream fos = new FileOutputStream(new File(d, fn));
        byte[] b = new byte[8192]; int r; while (len > 0 && (r = is.read(b, 0, Math.min(b.length, len))) != -1) { fos.write(b, 0, r); len -= r; } fos.close();
        showNotif("تم استلام ملف", fn);
    }
    private void showNotif(String t, String b) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(new NotificationChannel("tv", "TV", NotificationManager.IMPORTANCE_HIGH));
        nm.notify(2, createNotif(t, b));
    }
    private Notification createNotif(String t, String b) {
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "tv") : new Notification.Builder(this);
        return nb.setContentTitle(t).setContentText(b).setSmallIcon(android.R.drawable.ic_dialog_info).build();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
