package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;

/** أداة الاتصال بالتلفاز: ترسل رمز الاقتران، تغلق الاتصال دائماً، وتُظهر رسالة عند الفشل. */
public final class Net {
    private Net() {}

    public interface Result { void done(String body); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean pinDialogShown = false;

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Settings", Context.MODE_PRIVATE); }
    public static String ip(Context c) { return prefs(c).getString("tv_ip", "").trim(); }
    public static String pin(Context c) { return prefs(c).getString("pin", ""); }
    public static String base(Context c) { return "http://" + ip(c) + ":8080/"; }

    public static String q(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    public static HttpURLConnection open(Context c, String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(3000);
        con.setReadTimeout(8000);
        con.setRequestProperty("X-Pin", pin(c));
        return con;
    }

    /** طلب GET؛ يستدعي onOk على خيط الواجهة عند النجاح. */
    public static void get(final Activity act, final String url, final Result onOk) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = open(act, url);
                final int code = c.getResponseCode();
                if (code == 401) { askPin(act); return; }
                final String body = code == 200 ? readAll(c.getInputStream()) : null;
                act.runOnUiThread(() -> {
                    if (body != null) { if (onOk != null) onOk.done(body); }
                    else toast(act, "التلفاز رد بخطأ " + code);
                });
            } catch (Exception e) {
                fail(act);
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }

    /** إرسال صامت (للماوس والأوامر السريعة) */
    public static void send(final Context ctx, final String url) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try { c = open(ctx, url); c.getResponseCode(); } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    /** إرسال من خارج الواجهة (مثل المشاركة) مع رسالة نتيجة. */
    public static void fire(final Context ctx, final String url, final String okMsg) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = open(app, url);
                int code = c.getResponseCode();
                toast(app, code == 200 ? okMsg : code == 401 ? "رمز الاقتران غير صحيح. افتح Remote M92 وأدخله" : "فشل الإرسال (" + code + ")");
            } catch (Exception e) {
                toast(app, "تعذر الاتصال بالتلفاز");
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    /** فحص سريع: يعيد اسم التلفاز إن كان تطبيق TV_M92 يعمل على هذا العنوان. */
    public static String ping(String ip, int timeout) {
        HttpURLConnection c = null;
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(ip, 8080), timeout);
            s.close();
            c = (HttpURLConnection) new URL("http://" + ip + ":8080/ping").openConnection();
            c.setConnectTimeout(timeout); c.setReadTimeout(timeout * 2);
            if (c.getResponseCode() != 200) return null;
            String body = readAll(c.getInputStream()).trim();
            return body.startsWith("TV_M92") ? (body.contains("|") ? body.substring(body.indexOf('|') + 1) : "TV") : null;
        } catch (Exception e) {
            return null;
        } finally { if (c != null) c.disconnect(); }
    }

    public static void askPin(final Activity act) {
        act.runOnUiThread(() -> {
            if (act.isFinishing() || pinDialogShown) { toast(act, "رمز الاقتران مطلوب"); return; }
            pinDialogShown = true;
            final EditText in = new EditText(act);
            in.setInputType(InputType.TYPE_CLASS_NUMBER);
            in.setHint("مثال: 4821");
            in.setText(pin(act));
            new AlertDialog.Builder(act)
                .setTitle("رمز الاقتران")
                .setMessage("أدخل الرمز الظاهر على شاشة تطبيق التلفاز")
                .setView(in)
                .setPositiveButton("حفظ", (d, w) -> {
                    prefs(act).edit().putString("pin", in.getText().toString().trim()).apply();
                    toast(act, "تم حفظ الرمز، أعد المحاولة");
                })
                .setNegativeButton("إلغاء", null)
                .setOnDismissListener(d -> pinDialogShown = false)
                .show();
        });
    }

    /** يفتح نتائج بحث يوتيوب على التلفاز (يفتحها تطبيق YouTube للتلفاز) */
    public static void youtube(final Activity act, String query) {
        if (query == null || query.trim().isEmpty()) return;
        get(act, base(act) + "open?url=" + q("https://www.youtube.com/results?search_query=" + q(query.trim())),
            body -> toast(act, "يبحث الآن في يوتيوب على التلفاز"));
    }

    public static void fail(Activity act) {
        toast(act, "تعذر الاتصال بالتلفاز. تأكد من الـ IP وأن التطبيق يعمل");
    }

    public static void toast(final Context c, final String m) {
        MAIN.post(() -> Toast.makeText(c.getApplicationContext(), m, Toast.LENGTH_SHORT).show());
    }

    public static String readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int r;
        while ((r = is.read(b)) != -1) bo.write(b, 0, r);
        is.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    public static byte[] readBytes(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int r;
        while ((r = is.read(b)) != -1) bo.write(b, 0, r);
        is.close();
        return bo.toByteArray();
    }
}
