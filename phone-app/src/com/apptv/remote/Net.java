package com.apptv.remote;

import android.app.Activity;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** أداة اتصال موحّدة: تغلق الاتصال دائماً وتُظهر رسالة عند الفشل. */
public final class Net {
    private Net() {}

    public interface Result { void done(String body); }

    /** طلب GET في خيط منفصل. يستدعي onOk على خيط الواجهة إذا نجح. */
    public static void get(final Activity act, final String url, final Result onOk) {
        new Thread(new Runnable() { public void run() {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(3000);
                c.setReadTimeout(5000);
                final int code = c.getResponseCode();
                final String body = code == 200 ? readAll(c.getInputStream()) : null;
                act.runOnUiThread(new Runnable() { public void run() {
                    if (body != null) { if (onOk != null) onOk.done(body); }
                    else Toast.makeText(act, "التلفاز رد بخطأ " + code, Toast.LENGTH_SHORT).show();
                }});
            } catch (Exception e) {
                fail(act);
            } finally {
                if (c != null) c.disconnect();
            }
        }}).start();
    }

    public static void fail(final Activity act) {
        act.runOnUiThread(new Runnable() { public void run() {
            Toast.makeText(act, "تعذر الاتصال بالتلفاز. تأكد من الـ IP وأن الخادم يعمل", Toast.LENGTH_SHORT).show();
        }});
    }

    public static String readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[4096]; int r;
        while ((r = is.read(b)) != -1) bo.write(b, 0, r);
        is.close();
        return new String(bo.toByteArray(), "UTF-8");
    }
}
