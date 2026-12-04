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
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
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
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

                String requestLine = in.readLine();
                if (requestLine != null) {
                    if (requestLine.startsWith("GET /open?url=")) {
                        String url = requestLine.substring(14).split(" ")[0];
                        url = URLDecoder.decode(url, "UTF-8");
                        openUrl(url);
                    } else if (requestLine.startsWith("POST /upload")) {
                        handleUpload(socket, in, out);
                    }
                }
                out.println("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\n\r\nOK");
                socket.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleUpload(Socket socket, BufferedReader in, PrintWriter out) {
        try {
            String headerLine;
            String fileName = null;
            int contentLength = 0;
            while ((headerLine = in.readLine()) != null && !headerLine.isEmpty()) {
                if (headerLine.startsWith("X-Filename: ")) fileName = headerLine.substring(12).trim();
                if (headerLine.startsWith("Content-Length: ")) contentLength = Integer.parseInt(headerLine.substring(16).trim());
            }
            if (fileName == null) return;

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
            int bytesRead;
            while (contentLength > 0 && (bytesRead = in.read(buffer, 0, Math.min(buffer.length, contentLength))) != -1) {
                fos.write(buffer, 0, bytesRead);
                contentLength -= bytesRead;
            }
            fos.close();
            showNotification("تم استلام ملف", fileName + " -> " + folder);
        } catch (Exception e) { }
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
