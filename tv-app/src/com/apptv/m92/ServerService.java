package com.apptv.m92;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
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
        startForeground(1, createNotification("الخادم يعمل", "بانتظار الروابط..."));
        new Thread(new Runnable() {
            @Override
            public void run() {
                startServer();
            }
        }).start();
    }

    private void startServer() {
        try {
            ServerSocket serverSocket = new ServerSocket(PORT);
            while (true) {
                Socket socket = serverSocket.accept();
                try {
                    handleConnection(socket);
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    try { socket.close(); } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleConnection(Socket socket) throws Exception {
        InputStream is = socket.getInputStream();
        OutputStream os = socket.getOutputStream();

        ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
        int state = 0;
        int curr;
        while ((curr = is.read()) != -1) {
            headerBytes.write(curr);
            if (state == 0 && curr == '\r') state = 1;
            else if (state == 1 && curr == '\n') state = 2;
            else if (state == 2 && curr == '\r') state = 3;
            else if (state == 3 && curr == '\n') break;
            else state = 0;
        }

        String headers = new String(headerBytes.toByteArray(), "UTF-8");
        String[] lines = headers.split("\r\n");
        String requestLine = lines.length > 0 ? lines[0] : "";

        if (requestLine.startsWith("GET /open?url=")) {
            String url = requestLine.substring(14).split(" ")[0];
            url = URLDecoder.decode(url, "UTF-8");
            openUrl(url);
            os.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".getBytes("UTF-8"));
        } else if (requestLine.startsWith("POST /upload")) {
            String fileName = null;
            int contentLength = 0;
            for (String line : lines) {
                if (line.startsWith("X-Filename: ")) fileName = line.substring(12).trim();
                if (line.startsWith("Content-Length: ")) contentLength = Integer.parseInt(line.substring(16).trim());
            }
            if (fileName != null && contentLength > 0) {
                saveFile(is, fileName, contentLength);
            }
            os.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".getBytes("UTF-8"));
        } else {
            os.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".getBytes("UTF-8"));
        }
        os.flush();
    }

    private void saveFile(InputStream is, String fileName, int contentLength) throws Exception {
        String lower = fileName.toLowerCase();
        String folder = "Documents";
        if (lower.endsWith(".jpg") || lower.endsWith(".png") || lower.endsWith(".webp")) folder = "Pictures";
        else if (lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".m4a")) folder = "Music";
        else if (lower.endsWith(".mp4") || lower.endsWith(".mkv")) folder = "Videos";

        File dir = new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox/" + folder);
        if (!dir.exists()) dir.mkdirs();
        File file = new File(dir, fileName);

        FileOutputStream fos = new FileOutputStream(file);
        byte[] buffer = new byte[8192];
        int remaining = contentLength;
        while (remaining > 0) {
            int read = is.read(buffer, 0, Math.min(buffer.length, remaining));
            if (read == -1) break;
            fos.write(buffer, 0, read);
            remaining -= read;
        }
        fos.close();
        showNotification("تم استلام ملف", fileName + " -> " + folder);
    }

    private void openUrl(final String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        showNotification("تم استلام رابط", url);
    }

    private void showNotification(String title, String body) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel("tv_link", "TV Link", NotificationManager.IMPORTANCE_HIGH));
        }
        nm.notify(2, createNotification(title, body));
    }

    private Notification createNotification(String title, String text) {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) builder = new Notification.Builder(this, "tv_link");
        else builder = new Notification.Builder(this);
        return builder.setContentTitle(title).setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info).build();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
