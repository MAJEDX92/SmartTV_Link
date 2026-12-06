package com.apptv.remote;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;

/** رفع ملف للتلفاز بالبث المباشر (بدون تحميله كاملاً في الذاكرة). */
public final class Uploader {
    private Uploader() {}

    public static void upload(final Context ctx, final Uri uri) { send(ctx, uri, "upload", false); }

    /** عرض صورة/فيديو على التلفاز مؤقتاً (لا يُحفظ في مكتبة التلفاز) */
    public static void cast(final Context ctx, final Uri uri) { send(ctx, uri, "cast/media", true); }

    /** صورة خلفية ثابتة خلف واجهة تطبيق التلفاز (تُستبدل الخلفية السابقة إن وُجدت) */
    public static void background(final Context ctx, final Uri uri) { send(ctx, uri, "background", false); }

    private static void send(final Context ctx, final Uri uri, final String path, final boolean cast) {
        final Context app = ctx.getApplicationContext();
        if (!Net.configured(app)) { Net.toast(app, "احفظ IP التلفاز في Remote M92 أولاً"); return; }
        final String[] info = info(app, uri);
        Net.toast(app, cast ? "جاري التجهيز للعرض..." : "جاري إرسال " + info[0]);
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = Net.open(app, Net.base(app) + path);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setReadTimeout(60000);
                c.setRequestProperty("X-Filename", Net.q(info[0]));
                long size = Long.parseLong(info[1]);
                if (size >= 0 && size <= Integer.MAX_VALUE) c.setFixedLengthStreamingMode((int) size);
                InputStream is = app.getContentResolver().openInputStream(uri);
                OutputStream os = c.getOutputStream();
                byte[] buf = new byte[64 * 1024]; int r;
                while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                os.close(); is.close();
                int code = c.getResponseCode();
                Net.toast(app, code == 200 ? (cast ? "يُعرض الآن على التلفاز" : path.equals("background") ? "تم تغيير خلفية التطبيق" : "✓ وصل " + info[0])
                    : code == 401 ? "رمز الاقتران غير صحيح" : code == 403 ? "بانتظار موافقتك على التلفاز" : "فشل الإرسال (" + code + ")");
            } catch (Exception e) {
                Net.toast(app, "تعذر إرسال " + info[0]);
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }

    /** الاسم الحقيقي للملف وحجمه */
    static String[] info(Context ctx, Uri uri) {
        String name = "file", size = "-1";
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0 && c.getString(n) != null) name = c.getString(n);
                if (s >= 0 && !c.isNull(s)) size = String.valueOf(c.getLong(s));
            }
        } catch (Exception ignored) {
        } finally { if (c != null) c.close(); }
        return new String[]{name, size};
    }
}
