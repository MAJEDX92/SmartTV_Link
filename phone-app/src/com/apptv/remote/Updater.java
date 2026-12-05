package com.apptv.remote;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * التحديث من داخل التطبيق: يقرأ آخر إصدار من مستودع إصدارات خاص على GitHub (بتوكن قراءة فقط يُضاف وقت البناء)،
 * يُظهر إشعاراً عند وجود نسخة أحدث، ثم ينزّل الـ APK ويثبّته (بموافقة المستخدم كما يشترط أندرويد).
 */
public final class Updater {
    private Updater() {}

    /** مستودع خاص يحتوي ملفات الإصدارات فقط (بدون الكود) */
    public static final String FEED = "https://api.github.com/repos/MAJEDX92/SmartTV_Link-Updates/releases/latest";
    private static final String APK_ASSET = "Remote_M92.apk";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class Info {
        public int code;
        public String name, notes, apk;
    }

    public interface Result { void done(Info newer, String error); }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Updates", Context.MODE_PRIVATE); }

    @SuppressWarnings("deprecation")
    public static int currentCode(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    public static String currentName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    /** آخر تحديث معروف (من آخر فحص) أو null */
    public static Info cached(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getInt("code", 0) <= currentCode(c)) return null;
        Info i = new Info();
        i.code = p.getInt("code", 0); i.name = p.getString("name", ""); i.notes = p.getString("notes", ""); i.apk = p.getString("apk", "");
        return i;
    }

    /** فحص في الخلفية؛ النتيجة على خيط الواجهة */
    public static void check(final Context ctx, final Result cb) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            Info found = null; String err = null;
            HttpURLConnection c = null;
            try {
                if (Secrets.token().isEmpty()) throw new Exception("التحديث غير مفعّل في هذه النسخة");
                c = open(FEED, "application/vnd.github+json");
                int code = c.getResponseCode();
                if (code == 404) throw new Exception("لا توجد إصدارات منشورة بعد");
                if (code == 401 || code == 403) throw new Exception("صلاحية التحديث منتهية، ثبّت النسخة الجديدة يدوياً مرة واحدة");
                if (code != 200) throw new Exception("HTTP " + code);
                JSONObject j = new JSONObject(readAll(c.getInputStream()));
                Info i = new Info();
                i.code = Integer.parseInt(j.getString("tag_name").replaceAll("[^0-9]", ""));
                i.name = j.optString("name", String.valueOf(i.code));
                i.notes = j.optString("body", "");
                org.json.JSONArray assets = j.getJSONArray("assets");
                for (int a = 0; a < assets.length(); a++)
                    if (APK_ASSET.equals(assets.getJSONObject(a).optString("name"))) i.apk = assets.getJSONObject(a).getString("url");
                if (i.apk == null) throw new Exception("ملف التحديث غير موجود في الإصدار");
                prefs(app).edit().putLong("checked", System.currentTimeMillis()).putInt("code", i.code)
                    .putString("name", i.name).putString("notes", i.notes).putString("apk", i.apk).apply();
                if (i.code > currentCode(app)) found = i;
            } catch (Exception e) {
                err = e.getMessage() == null ? "تعذر الفحص" : e.getMessage();
            } finally { if (c != null) c.disconnect(); }
            final Info f = found; final String er = err;
            MAIN.post(() -> { if (cb != null) cb.done(f, er); });
        }).start();
    }

    /** فحص دوري هادئ: كل 6 ساعات كحد أقصى، ويُظهر إشعاراً إن وُجد تحديث */
    public static void autoCheck(final Context ctx) {
        if (System.currentTimeMillis() - prefs(ctx).getLong("checked", 0) < 6 * 3600 * 1000L) return;
        check(ctx, (newer, err) -> { if (newer != null) notifyAvailable(ctx, newer); });
    }

    public static void notifyAvailable(Context c, Info i) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            nm.createNotificationChannel(new NotificationChannel("updates", "التحديثات", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(c, MainActivity.class).putExtra("update", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 11, open, PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(c, "updates") : new Notification.Builder(c);
        nm.notify(9, nb.setSmallIcon(R.drawable.stat_update).setContentTitle("تحديث جديد متوفر · " + i.name)
            .setContentText(i.notes.isEmpty() ? "اضغط للتحديث الآن" : i.notes).setContentIntent(pi).setAutoCancel(true).build());
    }

    private static int immutable() { return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0; }
    private static int mutable() { return Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0; }

    /** نافذة تأكيد ثم تنزيل وتثبيت */
    public static void prompt(final Activity a, final Info i) {
        if (a.isFinishing()) return;
        new android.app.AlertDialog.Builder(a).setTitle("تحديث " + i.name)
            .setMessage((i.notes.isEmpty() ? "" : i.notes + "\n\n") + "الإصدار الحالي: " + currentName(a))
            .setPositiveButton("تحديث الآن", (d, w) -> install(a, i))
            .setNegativeButton("لاحقاً", null).show();
    }

    @SuppressWarnings("deprecation")
    public static void install(final Activity a, final Info i) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            toast(a, "اسمح للتطبيق بتثبيت التحديثات ثم أعد المحاولة");
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) {}
            return;
        }
        final ProgressDialog pd = new ProgressDialog(a);
        pd.setTitle("جاري تنزيل التحديث");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();
        download(a.getApplicationContext(), i, p -> MAIN.post(() -> pd.setProgress(p)), err -> MAIN.post(() -> {
            try { pd.dismiss(); } catch (Exception ignored) {}
            if (err != null) toast(a, err);
        }));
    }

    /** تنزيل وتثبيت بدون واجهة (يُستخدم عندما يطلب الجوال تحديث التلفاز) */
    public static void installHeadless(final Context c) {
        check(c, (newer, err) -> {
            if (newer == null) { toast(c, err != null ? err : "التطبيق محدّث"); return; }
            toast(c, "جاري تنزيل التحديث " + newer.name);
            download(c.getApplicationContext(), newer, null, e -> { if (e != null) toast(c, e); });
        });
    }

    interface Progress { void at(int percent); }
    interface Done { void done(String error); }

    private static void download(final Context app, final Info i, final Progress progress, final Done done) {
        new Thread(() -> {
            HttpURLConnection c = null;
            File apk = new File(app.getCacheDir(), "update.apk");
            try {
                c = open(i.apk, "application/octet-stream");
                if (c.getResponseCode() != 200) throw new Exception("فشل التنزيل (" + c.getResponseCode() + ")");
                long total = c.getContentLength();
                InputStream in = c.getInputStream();
                OutputStream out = new FileOutputStream(apk);
                byte[] buf = new byte[64 * 1024];
                long got = 0; int r, last = -1;
                while ((r = in.read(buf)) != -1) {
                    out.write(buf, 0, r);
                    got += r;
                    int p = total > 0 ? (int) (got * 100 / total) : 0;
                    if (progress != null && p != last) { progress.at(p); last = p; }
                }
                out.close(); in.close();
                commit(app, apk);
                done.done(null);
            } catch (Exception e) {
                done.done(e.getMessage() == null ? "فشل التحديث" : e.getMessage());
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    /** التثبيت عبر PackageInstaller (لا يحتاج FileProvider) */
    private static void commit(Context app, File apk) throws Exception {
        PackageInstaller pi = app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.getPackageName());
        int id = pi.createSession(params);
        PackageInstaller.Session s = pi.openSession(id);
        OutputStream out = s.openWrite("app.apk", 0, apk.length());
        InputStream in = new FileInputStream(apk);
        byte[] buf = new byte[64 * 1024]; int r;
        while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
        s.fsync(out);
        in.close(); out.close();
        Intent cb = new Intent(app, Status.class);
        s.commit(PendingIntent.getBroadcast(app, id, cb, PendingIntent.FLAG_UPDATE_CURRENT | mutable()).getIntentSender());
        s.close();
    }

    /** نتيجة التثبيت: أندرويد يطلب موافقة المستخدم فنعرض نافذته */
    public static class Status extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent intent) {
            int st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { c.startActivity(confirm); } catch (Exception e) { toast(c, "افتح التطبيق لإكمال التحديث"); }
                }
            } else if (st != PackageInstaller.STATUS_SUCCESS) {
                String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                toast(c, "لم يكتمل التحديث" + (msg != null ? ": " + msg : ""));
            }
        }
    }

    private static HttpURLConnection open(String url, String accept) throws Exception {
        // GitHub يحوّل تنزيل الملف لرابط مؤقت؛ نتبع التحويلات يدوياً ونرسل التوكن لـ api.github.com فقط
        for (int i = 0; i < 6; i++) {
            URL u = new URL(url);
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "M92-Updater");
            c.setRequestProperty("Accept", accept);
            if ("api.github.com".equals(u.getHost())) {
                c.setRequestProperty("Authorization", "Bearer " + Secrets.token());
                c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            }
            int code = c.getResponseCode();
            if (code / 100 == 3 && c.getHeaderField("Location") != null) {
                url = new URL(new URL(url), c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            return c;
        }
        throw new Exception("تحويلات كثيرة");
    }

    private static String readAll(InputStream is) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192]; int r;
        while ((r = is.read(b)) != -1) bo.write(b, 0, r);
        is.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    static void toast(final Context c, final String m) {
        MAIN.post(() -> Toast.makeText(c.getApplicationContext(), m, Toast.LENGTH_LONG).show());
    }
}
