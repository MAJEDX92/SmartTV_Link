package com.apptv.remote;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.UUID;

public class RemoteClient {
    public static final String CLOUD_ROOM = "smarttv_link_majedx92_pro";

    public static String requestText(String ip, String pathWithQuery) {
        if (ip != null && !ip.isEmpty()) {
            try {
                URL u = new URL("http://" + ip + ":8080" + pathWithQuery);
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(900);
                c.setReadTimeout(2500);
                if (c.getResponseCode() == 200) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line).append("\n");
                    r.close();
                    c.disconnect();
                    return sb.toString().trim();
                }
                c.disconnect();
            } catch (Exception ignored) {}
        }

        try {
            String reqId = UUID.randomUUID().toString().substring(0, 8);
            URL pubUrl = new URL("https://ntfy.sh/" + CLOUD_ROOM + "_cmd");
            HttpURLConnection pub = (HttpURLConnection) pubUrl.openConnection();
            pub.setRequestMethod("POST");
            pub.setDoOutput(true);
            pub.setConnectTimeout(4000);
            OutputStream os = pub.getOutputStream();
            os.write((reqId + "|GET " + pathWithQuery).getBytes("UTF-8"));
            os.flush();
            os.close();
            pub.getResponseCode();
            pub.disconnect();

            URL subUrl = new URL("https://ntfy.sh/" + CLOUD_ROOM + "_resp_" + reqId + "/raw?poll=1&since=all");
            for (int i = 0; i < 20; i++) {
                HttpURLConnection sub = null;
                try {
                    sub = (HttpURLConnection) subUrl.openConnection();
                    sub.setConnectTimeout(5000);
                    sub.setReadTimeout(5000);
                    if (sub.getResponseCode() == 200) {
                        BufferedReader r = new BufferedReader(new InputStreamReader(sub.getInputStream(), "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = r.readLine()) != null) sb.append(line).append("\n");
                        r.close();
                        String res = sb.toString().trim();
                        if (!res.isEmpty()) return res;
                    }
                } finally {
                    if (sub != null) sub.disconnect();
                }
                Thread.sleep(500);
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap fetchScreenshot(String ip) {
        if (ip != null && !ip.isEmpty()) {
            try {
                URL u = new URL("http://" + ip + ":8080/screenshot");
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(900);
                c.setReadTimeout(2000);
                InputStream is = c.getInputStream();
                Bitmap bmp = BitmapFactory.decodeStream(is);
                is.close();
                c.disconnect();
                if (bmp != null) return bmp;
            } catch (Exception ignored) {}
        }

        try {
            String reqId = UUID.randomUUID().toString().substring(0, 8);
            URL pubUrl = new URL("https://ntfy.sh/" + CLOUD_ROOM + "_cmd");
            HttpURLConnection pub = (HttpURLConnection) pubUrl.openConnection();
            pub.setRequestMethod("POST");
            pub.setDoOutput(true);
            pub.setConnectTimeout(4000);
            OutputStream os = pub.getOutputStream();
            os.write((reqId + "|GET /screenshot").getBytes("UTF-8"));
            os.flush();
            os.close();
            pub.getResponseCode();
            pub.disconnect();

            URL subUrl = new URL("https://ntfy.sh/" + CLOUD_ROOM + "_resp_" + reqId + "/json?poll=1&since=all");
            for (int i = 0; i < 6; i++) {
                Thread.sleep(600);
                HttpURLConnection sub = (HttpURLConnection) subUrl.openConnection();
                sub.setConnectTimeout(3000);
                BufferedReader r = new BufferedReader(new InputStreamReader(sub.getInputStream(), "UTF-8"));
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("\"url\":\"")) {
                        String imgUrl = line.split("\"url\":\"")[1].split("\"")[0];
                        r.close();
                        sub.disconnect();
                        InputStream imgStream = new URL(imgUrl).openStream();
                        Bitmap bmp = BitmapFactory.decodeStream(imgStream);
                        imgStream.close();
                        return bmp;
                    }
                }
                r.close();
                sub.disconnect();
            }
        } catch (Exception ignored) {}
        return null;
    }
}
