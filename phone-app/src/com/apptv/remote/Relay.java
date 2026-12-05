package com.apptv.remote;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;

/**
 * الاتصال بالتلفاز من خارج المنزل بدون تطبيقات إضافية.
 * يعمل كوسيط محلي داخل التطبيق (127.0.0.1:8090): كل طلب يُشفَّر ويُرسل عبر Firebase،
 * فتعمل كل الميزات (الأزرار، الكتابة، عرض الشاشة...) كما هي دون تغيير.
 */
public final class Relay {
    private Relay() {}

    public static final int PORT = 8090;
    private static final int MAX_BODY = 8 * 1024 * 1024; // الملفات الأكبر تُرسل من داخل المنزل
    private static ServerSocket server;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Relay", Context.MODE_PRIVATE); }
    public static String url(Context c) { return prefs(c).getString("url", ""); }
    static String room(Context c) { return prefs(c).getString("room", ""); }
    static String key(Context c) { return prefs(c).getString("key", ""); }
    public static boolean configured(Context c) { return !url(c).isEmpty() && !room(c).isEmpty() && !key(c).isEmpty(); }

    public static void save(Context c, String url, String roomAndKey) {
        String[] p = roomAndKey.trim().split("\\|");
        if (p.length != 2) throw new IllegalArgumentException("bad");
        String u = url.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (!u.startsWith("https://")) u = "https://" + u;
        prefs(c).edit().putString("url", u).putString("room", p[0]).putString("key", p[1]).apply();
    }

    public static void clear(Context c) { prefs(c).edit().clear().apply(); }

    /** يشغّل الوسيط المحلي إن لم يكن يعمل */
    public static synchronized void ensureProxy(Context ctx) {
        if (server != null && !server.isClosed()) return;
        final Context c = ctx.getApplicationContext();
        try {
            server = new ServerSocket(PORT, 16, InetAddress.getByName("127.0.0.1"));
            final ServerSocket ss = server;
            new Thread(() -> {
                while (!ss.isClosed()) {
                    try {
                        final Socket s = ss.accept();
                        new Thread(() -> serve(c, s)).start();
                    } catch (Exception e) { break; }
                }
            }, "relay-proxy").start();
        } catch (Exception ignored) {}
    }

    private static String node(Context c, String path) { return url(c) + "/rooms/" + room(c) + "/" + path + ".json"; }

    private static void serve(Context c, Socket s) {
        try {
            s.setSoTimeout(30000);
            InputStream is = s.getInputStream();
            OutputStream os = s.getOutputStream();
            ByteArrayOutputStream h = new ByteArrayOutputStream();
            int st = 0, ch;
            while ((ch = is.read()) != -1 && h.size() < 16384) {
                h.write(ch);
                if (st == 0 && ch == '\r') st = 1;
                else if (st == 1 && ch == '\n') st = 2;
                else if (st == 2 && ch == '\r') st = 3;
                else if (st == 3 && ch == '\n') break;
                else st = ch == '\r' ? 1 : 0;
            }
            String[] lines = new String(h.toByteArray(), "UTF-8").split("\r\n");
            String[] rl = lines[0].split(" ");
            JSONObject hdr = new JSONObject();
            int len = 0;
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon <= 0) continue;
                String k = lines[i].substring(0, colon).trim().toLowerCase(), v = lines[i].substring(colon + 1).trim();
                if (k.equals("content-length")) len = Integer.parseInt(v);
                else if (k.equals("x-device") || k.equals("x-device-name") || k.equals("x-filename")) hdr.put(k, v);
            }
            if (len > MAX_BODY) {
                reply(os, 413, "text/plain; charset=utf-8", "الملفات الكبيرة تُرسل وأنت في المنزل".getBytes("UTF-8"));
                return;
            }
            byte[] body = new byte[len];
            int got = 0, r;
            while (got < len && (r = is.read(body, got, len - got)) > 0) got += r;

            JSONObject req = new JSONObject().put("m", rl[0]).put("p", rl.length > 1 ? rl[1] : "/").put("h", hdr)
                    .put("ts", System.currentTimeMillis());
            if (len > 0) req.put("b", Base64.encodeToString(body, Base64.NO_WRAP));

            // 1) إرسال الأمر مشفّراً
            String id = new JSONObject(http(c, "POST", node(c, "cmd"),
                    new JSONObject().put("d", Crypto.encrypt(key(c), req.toString().getBytes("UTF-8"))).toString())).getString("name");

            // 2) انتظار النتيجة
            long deadline = System.currentTimeMillis() + 25000;
            while (System.currentTimeMillis() < deadline) {
                String res = http(c, "GET", node(c, "res/" + id), null);
                if (res != null && !res.equals("null")) {
                    http(c, "DELETE", node(c, "res/" + id), null);
                    JSONObject o = new JSONObject(new String(Crypto.decrypt(key(c), new JSONObject(res).getString("d")), "UTF-8"));
                    reply(os, o.getInt("s"), o.optString("t", "text/plain"), Base64.decode(o.optString("b", ""), Base64.NO_WRAP));
                    return;
                }
                Thread.sleep(120);
            }
            http(c, "DELETE", node(c, "cmd/" + id), null);
            reply(os, 504, "text/plain", "timeout".getBytes());
        } catch (Exception e) {
            try { reply(s.getOutputStream(), 502, "text/plain", "relay".getBytes()); } catch (Exception ignored) {}
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private static void reply(OutputStream os, int code, String type, byte[] body) throws Exception {
        os.write(("HTTP/1.1 " + code + " X\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes());
        os.write(body);
        os.flush();
    }

    private static String http(Context c, String method, String url, String json) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod(method);
        con.setConnectTimeout(10000);
        con.setReadTimeout(20000);
        if (json != null) {
            byte[] b = json.getBytes("UTF-8");
            con.setDoOutput(true);
            con.setFixedLengthStreamingMode(b.length);
            OutputStream o = con.getOutputStream();
            o.write(b);
            o.close();
        }
        int code = con.getResponseCode();
        if (code != 200) { con.disconnect(); throw new Exception("relay HTTP " + code); }
        String out = Net.readAll(con.getInputStream());
        con.disconnect();
        return out;
    }
}
