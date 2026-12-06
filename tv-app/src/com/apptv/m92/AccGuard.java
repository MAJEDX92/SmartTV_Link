package com.apptv.m92;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

/**
 * يراقب خدمة التحكم (إمكانية الوصول) ويعيد ربطها إذا انطفأت بعد الاستعداد أو الإقلاع.
 *
 * المبدأ نفسه الذي يستخدمه urTV: إذا كانت الخدمة مدرجة في القائمة لكن Android لا يشغّلها،
 * نكتب القائمة مرة بدون مدخلنا ثم نعيده، فيلتقط النظام التغيير ويربط الخدمة من جديد.
 * يحتاج هذا إلى صلاحية WRITE_SECURE_SETTINGS، وتُمنح مرة واحدة عبر ADB، فتبقى بعد الإقلاع.
 * لا نلمس مداخل التطبيقات الأخرى، ونحتفظ بها كما هي.
 */
final class AccGuard {
    static final String TAG = "M92Acc";
    private static final String LIST = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
    private static final String SWITCH = Settings.Secure.ACCESSIBILITY_ENABLED;
    /** كل كم ثانية نفحص الخدمة */
    private static final long EVERY_MS = 15_000;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context app;
    private static int missed;

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            check();
            main.postDelayed(this, EVERY_MS);
        }
    };

    private AccGuard() {}

    static void start(Context c) {
        app = c.getApplicationContext();
        main.removeCallbacks(tick);
        // حل جذري: نفرض تفعيل الخدمة فوراً عند كل بدء/إقلاع إن كانت لدينا الصلاحية، دون انتظار أن
        // نكتشف أنها مطفأة. إن لم تكن الصلاحية ممنوحة بعد، لا ضرر - نكتفي بالمراقبة الدورية.
        main.postDelayed(() -> { if (TvAccessibilityService.instance == null) heal(app); }, 2_500);
        main.postDelayed(tick, EVERY_MS);
    }

    static void check() {
        if (TvAccessibilityService.instance != null) { missed = 0; return; }
        // الخدمة مطفأة: نعيد فرضها فوراً في كل فحص (بلا انتظار عدة فحوص)، فتعود خلال ثوانٍ دائماً
        missed++;
        heal(app);
    }

    /** يعيد كتابة القائمة بحيث يلتقط Android التغيير ويربط خدمتنا. */
    static boolean heal(Context c) {
        if (c == null) return false;
        if (c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "لا توجد صلاحية WRITE_SECURE_SETTINGS");
            return false;
        }
        try {
            ContentResolver cr = c.getContentResolver();
            String ours = c.getPackageName() + "/" + c.getPackageName() + ".TvAccessibilityService";
            String rest = remove(Settings.Secure.getString(cr, LIST), ours);
            Settings.Secure.putInt(cr, SWITCH, 1);
            Settings.Secure.putString(cr, LIST, rest);
            Settings.Secure.putString(cr, LIST, rest.isEmpty() ? ours : rest + ":" + ours);
            Log.i(TAG, "أُعيد ربط خدمة التحكم");
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "فشلت إعادة الربط: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** يحذف عنصراً من قائمة مفصولة بنقطتين، ويترك بقية المدخلات كما هي. */
    static String remove(String list, String item) {
        if (list == null || list.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (String s : list.split(":")) {
            if (s.isEmpty() || s.equals(item)) continue;
            if (b.length() > 0) b.append(':');
            b.append(s);
        }
        return b.toString();
    }
}
