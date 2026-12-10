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
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;

public class ServerService extends 
Service {
    private static final int PORT = 
8080;
    private static final String 
CHANNEL_ID = "tv_channel";
    private ServerSocket serverSocket;
    private volatile boolean isRunning = 
true;

    private static final String CLOUD_ROOM = "smarttv_link_majedx92_pro";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(1, createNotif("الخادم يعمل", "متصل محلياً وسحابياً (4G/WiFi)"));

        startLocalServer();

        startCloudRelay();
    }


    @Override
    public int onStartCommand(android.content.Intent intent, int flags, int startId) {
        if (!isRunning) {
            isRunning = true;
            startLocalServer();
            startCloudRelay();
        }
        return START_STICKY;
    }

    private synchronized void startLocalServer() {
        if (!isRunning) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                while (isRunning) {
                    ServerSocket current = null;
                    try {
                        current = new ServerSocket();
                        current.setReuseAddress(true);
                        current.bind(new java.net.InetSocketAddress(PORT));
                        serverSocket = current;
                        Log.i("ServerService", "Local server listening on " + PORT);
                        while (isRunning && !current.isClosed()) {
                            final Socket s = current.accept();
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    handle(s);
                                }
                            }).start();
                        }
                    } catch (Exception e) {
                        if (isRunning) {
                            Log.e("ServerService", "Listener retry: " + e.getMessage());
                        }
                    } finally {
                        if (current != null) {
                            try { current.close(); } catch (Exception ignored) {}
                        }
                        if (serverSocket == current) serverSocket = null;
                    }
                    if (isRunning) {
                        try { Thread.sleep(2500); }
                        catch (InterruptedException ignored) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            }
        }, "TV-Local-Server").start();
    }

    private void startCloudRelay() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                while (isRunning) {
                    java.net.HttpURLConnection conn = null;
                    try {
                        java.net.URL url = new java.net.URL("https://ntfy.sh/" + CLOUD_ROOM + "_cmd/raw");
                        conn = (java.net.HttpURLConnection) url.openConnection();
                        conn.setConnectTimeout(10000);
                        conn.setReadTimeout(65000);
                        java.io.BufferedReader reader = new java.io.BufferedReader(
                                new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"));
                        String line;
                        while (isRunning && (line = reader.readLine()) != null) {
                            line = line.trim();
                            if (line.isEmpty() || !line.contains("|")) continue;
                            final String msg = line;
                            new Thread(new Runnable() {
                                @Override
                                public void run() { processCloudMessage(msg); }
                            }).start();
                        }
                        reader.close();
                    } catch (Exception e) {
                        try { Thread.sleep(2500); } catch (Exception ignored) {}
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                }
            }
        }).start();
    }

    private void processCloudMessage(String msg) {
        try {
            int sep = msg.indexOf('|');
            String reqId = msg.substring(0, sep);
            String req = msg.substring(sep + 1);
            java.net.URL respUrl = new java.net.URL("https://ntfy.sh/" + CLOUD_ROOM + "_resp_" + reqId);
            java.net.HttpURLConnection pub = (java.net.HttpURLConnection) respUrl.openConnection();
            pub.setRequestMethod("POST");
            pub.setDoOutput(true);
            pub.setConnectTimeout(5000);

            if (req.startsWith("GET /screenshot")) {
                byte[] frame = ScreenCaptureService.latestFrame;
                if (frame != null) {
                    pub.setRequestProperty("Filename", "screen.jpg");
                    OutputStream os = pub.getOutputStream();
                    os.write(frame);
                    os.flush();
                    os.close();
                } else {
                    OutputStream os = pub.getOutputStream();
                    os.write("no-frame".getBytes("UTF-8"));
                    os.flush();
                    os.close();
                }
            } else {
                String result = executeCommand(req);
                OutputStream os = pub.getOutputStream();
                os.write(result.getBytes("UTF-8"));
                os.flush();
                os.close();
            }
            pub.getResponseCode();
            pub.disconnect();
        } catch (Exception ignored) {}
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
            String headers = h.toString("UTF-8");
            String[] lines = headers.split("\r\n");
            String req = lines.length > 0 ? lines[0] : "";

            if (req.startsWith("GET /screenshot")) {
                byte[] frame = ScreenCaptureService.latestFrame;
                if (frame != null) {
                    os.write(("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: " + frame.length + "\r\n\r\n").getBytes());
                    os.write(frame);
                    os.flush();
                } else {
                    sendText(os, "no-frame");
                }
                return;
            }

            if (req.startsWith("POST /upload")) {
                String fn = null;
                int len = 0;
                for (String l : lines) {
                    if (l.startsWith("X-Filename: ")) fn = l.substring(12).trim();
                    if (l.startsWith("Content-Length: ")) len = Integer.parseInt(l.substring(16).trim());
                }
                if (fn != null && len > 0) saveFile(is, fn, len);
                sendText(os, "OK");
                return;
            }

            sendText(os, executeCommand(req));
        } catch (Exception e) {
            Log.e("ServerService", "Handle error: " + e.getMessage());
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private String executeCommand(String req) {
        String resp = "OK";
        try {
            if (req.startsWith("GET /ping")) {
                resp = "PONG";
            } else if (req.startsWith("GET /open?url=")) {
                String u = URLDecoder.decode(req.substring(14).split(" ")[0], "UTF-8");
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                showNotif("رابط", u);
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
                if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.typeText(v);
            } else if (req.startsWith("GET /mouse?")) {
                String q = req.split("\\?")[1].split(" ")[0];
                if (q.contains("show=true")) {
                    if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(true);
                } else if (q.contains("show=false")) {
                    if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.showMouse(false);
                } else if (q.contains("dx=")) {
                    String[] parts = q.split("&");
                    int dx = Integer.parseInt(parts[0].replace("dx=", ""));
                    int dy = Integer.parseInt(parts[1].replace("dy=", ""));
                    if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.moveMouse(dx, dy);
                }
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
        } catch (Exception e) {
            resp = "ERROR: " + e.getMessage();
        }
        return resp;
    }

    private void sendText(OutputStream os, String text) throws Exception {
        byte[] rb = text.getBytes("UTF-8");
        os.write(("HTTP/1.1 200 OK\r\nContent-Length: " + rb.length + "\r\n\r\n").getBytes());
        os.write(rb);
        os.flush();
    }
    private void performKey(String code) 
{
        if (code.equals("HOME")) {
            Intent i = new 
Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        }
        if 
(TvAccessibilityService.instance != null) TvAccessibilityService.instance.handleKey(code);
    }

    private void setVolume(String 
action) {
        AudioManager am = (AudioManager) 
getSystemService(Context.AUDIO_SERVICE);
        int cur = 
am.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = 
am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (action.equals("up")) 
am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.min(cur + 1, max), 0);
        else if (action.equals("down")) 
am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(cur - 1, 0), 0);
        else if (action.equals("mute")) 
am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
    }

    private void performMedia(String 
action) {
        int key = 
action.equals("playpause") ? 85 : action.equals("next") ? 87 : action.equals("prev") ? 88 : 0;
        if (key != 0) {
            Intent i = new 
Intent(Intent.ACTION_MEDIA_BUTTON);
            i.putExtra(Intent.EXTRA_KEY_EVENT, 
new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, key));
            sendOrderedBroadcast(i, 
null);
        }
    }

    private String listFiles(String 
path) {
        try {
            File dir = new 
File(Environment.getExternalStorageDirectory(), path);
            if (!dir.exists() || 
!dir.isDirectory()) return "";
            StringBuilder sb = new 
StringBuilder();
            File[] files = 
dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    sb.append(f.isDirectory() 
? "D" : "F").append("|").append(f.getName()).append("\n");
                }
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private String deletePath(String 
path) {
        try {
            File f = new 
File(Environment.getExternalStorageDirectory(), path);
            return f.delete() ? "OK" : 
"FAIL";
        } catch (Exception e) {
            return "FAIL";
        }
    }

    private String renamePath(String 
from, String to) {
        try {
            File f1 = new 
File(Environment.getExternalStorageDirectory(), from);
            File f2 = new 
File(Environment.getExternalStorageDirectory(), to);
            return f1.renameTo(f2) ? 
"OK" : "FAIL";
        } catch (Exception e) {
            return "FAIL";
        }
    }

    private void saveFile(InputStream 
is, String fn, int len) {
        FileOutputStream fos = null;
        try {
            String f = fn.toLowerCase();
            String dir = "Documents";
            if (f.endsWith(".jpg") || 
f.endsWith(".png")) dir = "Pictures";
            else if (f.endsWith(".mp3")) 
dir = "Music";
            else if (f.endsWith(".mp4")) 
dir = "Videos";

            File d = new 
File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox/" + dir);
            if (!d.exists()) d.mkdirs();

            File outFile = new File(d, 
fn);
            fos = new 
FileOutputStream(outFile);
            byte[] b = new byte[8192];
            int r;
            while (len > 0 && (r = 
is.read(b, 0, Math.min(b.length, len))) != -1) {
                fos.write(b, 0, r);
                len -= r;
            }
            showNotif("ملف", fn);
        } catch (Exception e) {
            Log.e("ServerService", "Save  file error: " + e.getMessage());
        } finally {
            try { if (fos != null) 
fos.close(); } catch (Exception ignored) {}
        }
    }

    private void showNotif(String t, 
String b) {
        NotificationManager nm = 
(NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(2, createNotif(t, b));
    }

    private void 
createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 
Build.VERSION_CODES.O) {
            NotificationManager nm = 
(NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel channel 
= new NotificationChannel(CHANNEL_ID, "TV Service", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(channel);
        }
    }

    private Notification 
createNotif(String t, String b) {
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= 
Build.VERSION_CODES.O) {
            nb = new 
Notification.Builder(this, CHANNEL_ID);
        } else {
            nb = new 
Notification.Builder(this);
        }
        return nb.setContentTitle(t)
                .setContentText(b)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .build();
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        super.onDestroy();
        if (serverSocket != null) {
            try { serverSocket.close(); 
} catch (Exception ignored) {}
        }
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
