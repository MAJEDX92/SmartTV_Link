package com.apptv.m92;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;

/** كل ما يخص التلفاز: الاتصال، الصلاحيات، الإشعارات والبث، الملفات، وعام. */
public class SettingsActivity extends BaseActivity {
    private static final int REQ_MIRROR = 7;
    private static final int REQ_AUDIO_PERM = 8;
    private LinearLayout list;
    private SharedPreferences prefs;
    private final Handler handler = new Handler();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.header(this, R.drawable.ic_settings, "الإعدادات", "TV M92 · الإصدار " + Updater.currentName(this));
        list = findViewById(R.id.listContainer);
        prefs = Pin.prefs(this);
    }

    @Override protected void onResume() { super.onResume(); build(); }

    private void build() {
        View focused = getCurrentFocus();
        int focusIndex = focused != null ? list.indexOfChild(focused) : -1;
        list.removeAllViews();
        boolean acc = TvAccessibilityService.instance != null;

        Ui.section(this, list, "الاتصال");
        Ui.row(this, list, R.drawable.ic_tv, "عنوان التلفاز", "اكتبه في Remote M92 أو استخدم البحث التلقائي", MainActivity.getIp() + ":8080");
        row(R.drawable.ic_cast, "الاتصال عبر الإنترنت", Relay.configured(this)
                ? "مشفّر · يعمل من أي مكان · اضغط لإلغاء الربط" : "يُفعّل من إعدادات الريموت وأنت في المنزل",
            Relay.status, v -> {
            if (Relay.configured(this)) confirm("إلغاء الاتصال عبر الإنترنت؟ ستحتاج ربطه من جديد.", () -> { Relay.disable(this); build(); });
        });
        String ts = MainActivity.getTailscaleIp();
        if (ts != null) row(R.drawable.ic_cast, "Tailscale (اختياري)", ts != null ? "اكتب هذا العنوان في إعدادات الريموت › من خارج المنزل"
                : "ثبّت Tailscale على التلفاز والجوال بنفس الحساب", ts != null ? ts : "غير مفعّل", v -> {
            android.content.Intent i = getPackageManager().getLeanbackLaunchIntentForPackage("com.tailscale.ipn");
            if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.tailscale.ipn");
            if (i != null) startActivity(i); else toast("ثبّت Tailscale من متجر Google Play على التلفاز");
        });
        // رمز الاقتران لا يُعرض هنا بعد اليوم: يُدار من تطبيق الجوال فقط. نعرضه مرة واحدة فقط عند عدم
        // وجود أي جوال موثوق بعد (أول إعداد)، لأنه لا توجد وسيلة أخرى لمعرفته حينها.
        if (Devices.list(this).isEmpty())
            Ui.row(this, list, R.drawable.ic_refresh, "رمز الاقتران (أول إعداد فقط)",
                "أدخله في Remote M92 الآن؛ سيختفي هذا السطر بعد موافقة أول جوال", Pin.get(this));
        // ثابت من هذه الشاشة: لا يمكن إيقاف الخادم من هنا، فهو قناة التحكم الوحيدة؛ التحكم به (إعادة تشغيل
        // المنفذ عند الحاجة) صار من إعدادات الريموت فقط.
        Ui.row(this, list, R.drawable.ic_power, "الخادم", "يستقبل أوامر الريموت على المنفذ 8080 · يُدار من الجوال فقط",
            ServerService.running ? "يعمل" : "متوقف");

        Ui.section(this, list, "الأجهزة");
        // طلب الموافقة وقائمة الأجهزة أصبحا للقراءة فقط هنا؛ التفعيل والإلغاء من إعدادات الريموت فقط.
        Ui.row(this, list, R.drawable.ic_check, "طلب موافقة للأجهزة الجديدة", "يُدار من الجوال فقط",
            Pin.prefs(this).getBoolean("approve_devices", true) ? "نعم" : "لا");
        java.util.List<String[]> devs = Devices.list(this);
        if (devs.isEmpty()) Ui.row(this, list, R.drawable.ic_mouse, "لا توجد أجهزة مسموحة بعد", "اتصل من Remote M92 ووافق على الطلب", null);
        for (final String[] dv : devs)
            Ui.row(this, list, R.drawable.ic_mouse, dv[1], "مسموح · إلغاء السماح من إعدادات الريموت فقط", "✓");

        Ui.section(this, list, "الصلاحيات");
        row(R.drawable.ic_mouse, "خدمة التحكم", "مطلوبة للأسهم والكتابة والماوس وعرض الشاشة", acc ? "مفعّلة ✓" : "غير مفعّلة", v -> {
            toast("اختر TV_M92 ثم فعّلها");
            open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        boolean storage = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager();
        row(R.drawable.ic_folder, "الوصول إلى الملفات", "لحفظ الملفات المستلمة وعرض المكتبة", storage ? "مسموح ✓" : "غير مسموح", v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                open(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        });
        boolean overlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
        row(R.drawable.ic_apps, "الظهور فوق التطبيقات", "احتياطي لفتح الروابط والتطبيقات إن لم تعمل خدمة التحكم", overlay ? "مسموح ✓" : "غير مسموح", v ->
            open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));

        Ui.section(this, list, "الإشعارات والبث");
        toggle(R.drawable.ic_inbox, "إشعار عائم عند وصول ملف", "يظهر فوق أي تطبيق وأنت تشاهد التلفاز", "float_notice");
        Ui.row(this, list, R.drawable.ic_screen, "عرض الشاشة بدون موافقة",
            "يبدأ تلقائياً عندما يفتحه الجوال المقترن (عبر خدمة التحكم)",
            TvAccessibilityService.canCapture() ? "جاهز ✓" : Build.VERSION.SDK_INT < 30 ? "غير مدعوم" : "فعّل خدمة التحكم");
        boolean mAlways = prefs.getBoolean("mirror_always", false);
        row(R.drawable.ic_video, "بث عالي السلاسة + الصوت", "يبقى مفعّلاً دائماً ويبدأ تلقائياً بعد الإقلاع · تُؤكَّد الموافقة تلقائياً",
            ScreenCaptureService.active ? "يعمل" + (mAlways ? " · دائم" : "") : mAlways ? "دائم (بانتظار البدء)" : "متوقف", v -> {
            if (ScreenCaptureService.active) {
                prefs.edit().putBoolean("mirror_always", false).apply();
                stopService(new Intent(this, ScreenCaptureService.class));
                handler.postDelayed(this::build, 400);
            } else {
                prefs.edit().putBoolean("mirror_always", true).apply(); // يبقى مفعّلاً عبر الإقلاع
                if (Build.VERSION.SDK_INT >= 29 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_AUDIO_PERM);
                startActivityForResult(((MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), REQ_MIRROR);
            }
        });

        Ui.section(this, list, "الملفات");
        Ui.row(this, list, R.drawable.ic_folder, "مجلد الحفظ", "كل ملف يُحفظ تلقائياً في مجلده حسب نوعه · حذف الملفات من إعدادات الريموت فقط", "Download/TV_Inbox");

        Ui.section(this, list, "المظهر");
        list.addView(ThemePicker.build(this, (t, f) -> recreate()));

        Ui.section(this, list, "التحديثات");
        Updater.Info upd = Updater.cached(this);
        row(R.drawable.ic_update, upd != null ? "تحديث متوفر · " + upd.name : "البحث عن تحديث",
            "الإصدار الحالي " + Updater.currentName(this), upd != null ? "تحديث" : null, v -> {
            toast("جاري البحث...");
            Updater.check(this, (newer, err) -> {
                if (newer != null) Updater.prompt(this, newer);
                else toast(err != null ? err : "لديك أحدث إصدار ✓");
                build();
            });
        });

        Ui.section(this, list, "عام");
        toggle(R.drawable.ic_check, "التشغيل التلقائي", "تشغيل الخادم عند تشغيل التلفاز", "autostart");
        Ui.row(this, list, R.drawable.ic_tv, "حول التطبيق", "صمم في KSA بواسطة MAJED Al-ZAHRANI", Updater.currentName(this));

        View target = focusIndex >= 0 && focusIndex < list.getChildCount() ? list.getChildAt(focusIndex) : null;
        if (target == null || !target.isFocusable()) {
            for (int i = 0; i < list.getChildCount(); i++) if (list.getChildAt(i).isFocusable()) { target = list.getChildAt(i); break; }
        }
        if (target != null) target.requestFocus();
    }

    private void row(int icon, String title, String sub, String value, View.OnClickListener l) {
        Ui.row(this, list, icon, title, sub, value).setOnClickListener(l);
    }

    private void toggle(int icon, String title, String sub, final String key) {
        row(icon, title, sub, prefs.getBoolean(key, true) ? "نعم" : "لا", v -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, true)).apply();
            build();
        });
    }

    private void confirm(String msg, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(msg).setPositiveButton("نعم", (d, w) -> yes.run()).setNegativeButton("إلغاء", null).show();
    }

    private void open(Intent i) {
        try { startActivity(i); } catch (Exception e) { toast("هذا الإعداد غير متاح في تلفازك"); }
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private static void deleteRec(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) { if (k.isDirectory()) deleteRec(k); k.delete(); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_MIRROR && res == RESULT_OK && data != null) {
            Intent si = new Intent(this, ScreenCaptureService.class).putExtra("data", data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si); else startService(si);
            handler.postDelayed(this::build, 800);
        }
    }
}
