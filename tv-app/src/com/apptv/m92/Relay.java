package com.apptv.m92;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * الاتصال من خارج المنزل بدون تطبيقات إضافية.
 * التلفاز يستمع لأوامر مشفّرة في «غرفة» سرية على Firebase Realtime Database،
 * ينفذها على خادمه المحلي، ثم يكتب النتيجة مشفّرة. لا يوجد منفذ مفتوح على الراوتر.
 */
public final class Relay {
    private Relay() {}
    private static final String TAG = "TV_M92_Relay";

    public static volatile String status = "غير مفعّل";
    private static volatile boolean running;
    private static volatile HttpURLConnection stream;
    private static Thread thread;
    private static final ExecutorService exec = Executors.newFixedThreadPool(3);

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Relay", Context.MODE_PRIVATE); }
    static String url(Context c) { return prefs(c).getString("url", ""); }
    static String room(Context c) { return prefs(c).getString("room", ""); }
    static String key(Context c) { return prefs(c).getString("key", ""); }
    public static boolean configured(Context c) { return !url(c).isEmpty() && !room(c).isEmpty() && !key(c).isEmpty(); }

    /** يُستدعى من الجوال داخل المنزل: ينشئ غرفة ومفتاحاً جديدين ويعيدهما للجوال */
    public static String setup(Context c, String dbUrl) {
        String u = dbUrl.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (!u.startsWith("https://")) u = "https://" + u;
        String room = Crypto.newRoom(), key = Crypto.newKey();
        prefs(c).edit().putString("url", u).putString("room", room).putString("key", key).apply();
        start(c);
        return room + "|" + key;
    }

    public static void disable(Context c) {
        prefs(c).edit().clear().apply();
        stop();
        status = "غير مفعّل";
    }

    public static synchronized void start(Context ctx) {
        stop();
        final Context c = ctx.getApplicationContext();
        if (!configured(c)) { status = "غير مفعّل"; return; }
        running = true;
        thread = new Thread(() -> loop(c), "relay");
        thread.start();
    }

    public static synchronized void stop() {
        running = false;
        HttpURLConnection s = stream;
        if (s != null) try { s.disconnect(); } catch (Exception ignored) {}
        if (thread != null) thread.interrupt();
        thread = null;
    }

    private static String node(Context c, String path) { return url(c) + "/rooms/" + room(c) + "/" + path + ".json"; }

    /** يستمع للأوامر بتدفق مباشر (Server-Sent Events) ويعيد الاتصال تلقائياً */
    private static void loop(Context c) {
        int backoff = 2000;
        while (running) {
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(node(c, "cmd")).openConnection();
                con.setRequestProperty("Accept", "text/event-stream");
                con.setConnectTimeout(10000);
                con.setReadTimeout(70000); // Firebase يرسل keep-alive كل 30 ثانية
                stream = con;
                int code = con.getResponseCode();
                if (code != 200) { status = "خطأ " + code + " · تحقق من قواعد Firebase"; throw new Exception("HTTP " + code); }
                status = "متصل ✓";
                backoff = 2000;
                BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                String line, event = null;
                while (running && (line = r.readLine()) != null) {
                    if (line.startsWith("event:")) event = line.substring(6).trim();
                    else if (line.startsWith("data:") && ("put".equals(event) || "patch".equals(event))) onData(c, line.substring(5).trim());
                    else if (line.startsWith("data:") && ("cancel".equals(event) || "auth_revoked".equals(event))) break;
                }
            } catch (Exception e) {
                if (!running) break;
                if (!status.startsWith("خطأ")) status = "إعادة الاتصال...";
                Log.w(TAG, "stream", e);
                try { Thread.sleep(backoff); } catch (InterruptedException ie) { break; }
                backoff = Math.min(backoff * 2, 30000);
            }
        }
    }

    private static void onData(Context c, String json) throws Exception {
        JSONObject j = new JSONObject(json);
        String path = j.optString("path", "/");
        Object data = j.opt("data");
        if (!(data instanceof JSONObject)) return;
        JSONObject d = (JSONObject) data;
        if (path.equals("/")) {
            for (Iterator<String> it = d.keys(); it.hasNext(); ) {
                String id = it.next();
                Object o = d.opt(id);
                if (o instanceof JSONObject) handle(c, id, (JSONObject) o);
            }
        } else {
            String id = path.substring(1);
            if (!id.contains("/")) handle(c, id, d);
        }
    }

    /** ينفذ الأمر على الخادم المحلي (نفس صلاحيات الرمز والموافقة) ويكتب النتيجة مشفّرة */
    private static void handle(final Context c, final String id, final JSONObject cmd) {
        exec.submit(() -> {
            try {
                JSONObject req = new JSONObject(new String(Crypto.decrypt(key(c), cmd.getString("d")), "UTF-8"));
                // حماية من إعادة إرسال أمر قديم
                if (Math.abs(System.currentTimeMillis() - req.optLong("ts", 0)) > 120000) { delete(c, "cmd/" + id); return; }
                JSONObject res = local(c, req);
                put(c, "res/" + id, new JSONObject().put("d", Crypto.encrypt(key(c), res.toString().getBytes("UTF-8"))).toString());
            } catch (Exception e) {
                Log.w(TAG, "cmd " + id, e);
            } finally {
                try { delete(c, "cmd/" + id); } catch (Exception ignored) {}
            }
        });
    }

    private static JSONObject local(Context c, JSONObject req) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL("http://127.0.0.1:8080" + req.getString("p")).openConnection();
        con.setConnectTimeout(3000);
        con.setReadTimeout(20000);
        con.setRequestMethod(req.optString("m", "GET"));
        con.setRequestProperty("X-Pin", Pin.get(c));
        JSONObject h = req.optJSONObject("h");
        if (h != null) for (String k : new String[]{"x-device", "x-device-name", "x-filename"})
            if (h.has(k)) con.setRequestProperty(k, h.getString(k));
        String b64 = req.optString("b", "");
        if (!b64.isEmpty()) {
            byte[] body = Base64.decode(b64, Base64.NO_WRAP);
            con.setDoOutput(true);
            con.setFixedLengthStreamingMode(body.length);
            OutputStream os = con.getOutputStream();
            os.write(body);
            os.close();
        }
        int code = con.getResponseCode();
        InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
        byte[] out = in == null ? new byte[0] : readAll(in);
        String type = con.getContentType();
        con.disconnect();
        return new JSONObject().put("s", code).put("t", type == null ? "text/plain" : type)
                .put("b", Base64.encodeToString(out, Base64.NO_WRAP));
    }

    private static void put(Context c, String path, String json) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(node(c, path)).openConnection();
        con.setRequestMethod("PUT");
        con.setDoOutput(true);
        con.setConnectTimeout(10000);
        con.setReadTimeout(20000);
        byte[] b = json.getBytes("UTF-8");
        con.setFixedLengthStreamingMode(b.length);
        OutputStream os = con.getOutputStream();
        os.write(b);
        os.close();
        con.getResponseCode();
        con.disconnect();
    }

    private static void delete(Context c, String path) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(node(c, path)).openConnection();
        con.setRequestMethod("DELETE");
        con.setConnectTimeout(10000);
        con.getResponseCode();
        con.disconnect();
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384]; int r;
        while ((r = in.read(b)) != -1) bo.write(b, 0, r);
        in.close();
        return bo.toByteArray();
    }
}
