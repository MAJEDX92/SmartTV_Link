package com.apptv.m92;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;

public class ServerService extends Service {
    private static final int PORT = 8080;

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannel();
        Notification n = createNotif("الخادم يعمل", "بانتظار الأوامر...");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(1, n);
        new Thread(new Runnable() {
            public void run() {
                try {
                    ServerSocket ss = new ServerSocket(PORT);
                    while (true) {
                        final Socket s = ss.accept();
                        new Thread(new Runnable() {
                            public void run() { handle(s); }
                        }).start();
                    }
                } catch (Exception e) { }
            }
        }).start();
    }

    private void handle(Socket s) {
        try {
            InputStream is = s.getInputStream();
            OutputStream os = s.getOutputStream();

            ByteArrayOutputStream h = new ByteArrayOutputStream();
            int st = 0, c;
            while ((c = is.read()) != -1) {
                h.write(c);
                if (st == 0 && c == '\r') st = 1;
                else if (st == 1 && c == '\n') st = 2;
                else if (st == 2 && c == '\r') st = 3;
                else if (st == 3 && c == '\n') break;
                else st = 0;
            }

            String headers = new String(h.toByteArray(), "UTF-8");
            String[] lines = headers.split("\r\n");
            String req = lines.length > 0 ? lines[0] : "";

            // ===== SCREENSHOT =====
            if (req.startsWith("GET /screenshot")) {
                byte[] frame = ScreenCaptureService.latestFrame;
                if (frame != null) {
                    os.write(("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: " + frame.length + "\r\n\r\n").getBytes());
                    os.write(frame);
                    os.flush();
                    s.close();
                    return;
                } else {
                    sendText(os, "no-frame");
                    s.close();
                    return;
                }
            }

            String resp = "OK";

            if (req.startsWith("GET /open?url=")) {
                String u = URLDecoder.decode(req.substring(14).split(" ")[0], "UTF-8");
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                showNotif("رابط", u);
            } else if (req.startsWith("POST /upload")) {
                String fn = null;
                int len = 0;
                for (String l : lines) {
                    String ll = l.toLowerCase();
                    if (ll.startsWith("x-filename:")) fn = new File(URLDecoder.decode(l.substring(11).trim(), "UTF-8")).getName();
                    if (ll.startsWith("content-length:")) len = Integer.parseInt(l.substring(15).trim());
                }
                if (fn != null && len > 0) saveFile(is, fn, len);
            } else if (req.startsWith("GET /key?")) {
                String v = URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8");
                performKey(v);
            } else if (req.startsWith("GET /volume?")) {
                String v = URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8");
                setVolume(v);
            } else if (req.startsWith("GET /media?")) {
                String v = URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8");
                performMedia(v);
            } else if (req.startsWith("GET /type?")) {
                String v = URLDecoder.decode(req.split("v=")[1].split(" ")[0], "UTF-8");
                resp = (TvAccessibilityService.instance != null && TvAccessibilityService.instance.typeText(v)) ? "OK" : "NO_FIELD";
            } else if (req.startsWith("GET /mouse?")) {
                String q = req.split("\\?")[1].split(" ")[0];
                try {
                    if (q.contains("show=true")) {
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(true);
                    } else if (q.contains("show=false")) {
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(false);
                    } else if (q.contains("click=")) {
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.clickMouse();
                    } else if (q.contains("scroll=")) {
                        int amount = Integer.parseInt(q.split("scroll=")[1].split("&")[0]);
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.scroll(amount);
                    } else if (q.contains("dx=")) {
                        int dx = Integer.parseInt(q.split("&")[0].replace("dx=", ""));
                        int dy = Integer.parseInt(q.split("&")[1].replace("dy=", ""));
                        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.moveMouse(dx, dy);
                    }
                } catch (Exception e) { }
            } else if (req.startsWith("GET /list?")) {
                String p = URLDecoder.decode(req.split("path=")[1].split(" ")[0], "UTF-8");
                resp = listFiles(p);
            } else if (req.startsWith("GET /delete?")) {
                String p = URLDecoder.decode(req.split("path=")[1].split(" ")[0], "UTF-8");
                resp = deletePath(p);
            } else if (req.startsWith("GET /rename?")) {
                String f = URLDecoder.decode(req.split("from=")[1].split("&")[0], "UTF-8");
                String t = URLDecoder.decode(req.split("to=")[1].split(" ")[0], "UTF-8");
                resp = renamePath(f, t);
            }

            sendText(os, resp);
            s.close();
        } catch (Exception e) { }
    }

    private void sendText(OutputStream os, String text) throws Exception {
        byte[] rb = text.getBytes("UTF-8");
        os.write(("HTTP/1.1 200 OK\r\nContent-Length: " + rb.length + "\r\n\r\n").getBytes());
        os.write(rb);
        os.flush();
    }

    private void performKey(String code) {
        if (code.equals("HOME")) {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        }
        if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.handleKey(code);
    }

    private void setVolume(String action) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (action.equals("up")) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.min(cur + 1, max), 0);
        else if (action.equals("down")) am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(cur - 1, 0), 0);
        else if (action.equals("mute")) am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
    }

    private void performMedia(String action) {
        int key = action.equals("playpause") ? 85 : action.equals("next") ? 87 : action.equals("prev") ? 88 : 0;
        if (key != 0) {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, key));
        }
    }

    private String listFiles(String path) {
        try {
            File dir = new File(Environment.getExternalStorageDirectory(), path);
            if (!dir.exists() || !dir.isDirectory()) return "";
            StringBuilder sb = new StringBuilder();
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) {
                sb.append(f.isDirectory() ? "D" : "F").append("|").append(f.getName()).append("\n");
            }
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private String deletePath(String path) {
        try {
            File f = new File(Environment.getExternalStorageDirectory(), path);
            return f.delete() ? "OK" : "FAIL";
        } catch (Exception e) { return "FAIL"; }
    }

    private String renamePath(String from, String to) {
        try {
            File f1 = new File(Environment.getExternalStorageDirectory(), from);
            File f2 = new File(Environment.getExternalStorageDirectory(), to);
            return f1.renameTo(f2) ? "OK" : "FAIL";
        } catch (Exception e) { return "FAIL"; }
    }

    private void saveFile(InputStream is, String fn, int len) throws Exception {
        String f = fn.toLowerCase();
        String dir = "Documents";
        if (f.endsWith(".jpg") || f.endsWith(".png")) dir = "Pictures";
        else if (f.endsWith(".mp3")) dir = "Music";
        else if (f.endsWith(".mp4")) dir = "Videos";
        File d = new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox/" + dir);
        if (!d.exists()) d.mkdirs();
        FileOutputStream fos = new FileOutputStream(new File(d, fn));
        byte[] b = new byte[8192];
        int r;
        while (len > 0 && (r = is.read(b, 0, Math.min(b.length, len))) != -1) {
            fos.write(b, 0, r);
            len -= r;
        }
        fos.close();
        showNotif("ملف", fn);
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("tv", "TV", NotificationManager.IMPORTANCE_HIGH));
        }
    }

    private void showNotif(String t, String b) {
        ensureChannel();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(2, createNotif(t, b));
    }

    private Notification createNotif(String t, String b) {
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nb = new Notification.Builder(this, "tv");
        else nb = new Notification.Builder(this);
        return nb.setContentTitle(t).setContentText(b).setSmallIcon(android.R.drawable.ic_dialog_info).build();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
