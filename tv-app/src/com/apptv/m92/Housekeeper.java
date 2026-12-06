package com.apptv.m92;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;

/**
 * تنظيف تلقائي يومي بلا أي تدخل: يحذف ملفات الكاش القديمة (صور العرض المؤقتة أثناء "البث على
 * الشاشة"، ملف تحديث نزل وركّب ولم يعد له داعٍ)، وأي ملف فارغ/تالف خلّفه انقطاع نادر أثناء
 * استلام ملف من الجوال، ويضغط سجل "الملفات المستلمة" من المسارات التي لم تعد موجودة.
 * الهدف إبقاء مساحة التخزين والذاكرة نظيفة فيعمل التلفاز بسلاسة أكبر مع الوقت بدل أن يتراكم فيه
 * ملفات زائدة تدريجياً. يمكن أيضاً تشغيله فوراً من الجوال (زر "تنظيف الآن").
 */
final class Housekeeper {
    private static final String TAG = "M92Clean";
    private static final long CHECK_EVERY_MS = 60 * 60 * 1000L; // يفحص كل ساعة هل حان موعد التنظيف اليومي
    private static final long DAY_MS = 24 * 60 * 60 * 1000L;
    private static final long CACHE_MIN_AGE_MS = 60 * 60 * 1000L; // لا يلمس ملف كاش أحدث من ساعة (قد يكون قيد الاستخدام الآن)

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context app;
    /** آخر نتيجة تنظيف، ليراها الجوال عبر /cache/status */
    static volatile String lastResult = "لم يُنظَّف بعد";

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            maybeRun();
            main.postDelayed(this, CHECK_EVERY_MS);
        }
    };

    private Housekeeper() {}

    static void start(Context c) {
        app = c.getApplicationContext();
        main.removeCallbacks(tick);
        main.postDelayed(tick, 10_000); // أول فحص بعد الإقلاع بقليل، دون تأخير بدء الخادم
    }

    private static void maybeRun() {
        long last = prefs().getLong("last", 0);
        if (System.currentTimeMillis() - last >= DAY_MS) runNow();
    }

    /** تنظيف فوري؛ يُستدعى تلقائياً كل 24 ساعة، أو يدوياً من الجوال عبر /cache/clean */
    static synchronized String runNow() {
        long files = 0, bytes = 0;
        long now = System.currentTimeMillis();

        long[] r1 = wipeOld(app.getCacheDir(), now - CACHE_MIN_AGE_MS);
        files += r1[0]; bytes += r1[1];

        for (String cat : Media.CATEGORIES) {
            File[] list = Media.folder(cat).listFiles();
            if (list == null) continue;
            for (File f : list) {
                if (f.isFile() && f.length() == 0 && f.delete()) files++;
            }
        }

        Media.compactReceivedLog(app);

        prefs().edit().putLong("last", now).apply();
        lastResult = (files == 0 ? "لا توجد ملفات زائدة" : files + " ملف · " + Media.size(bytes) + " محرَّرة");
        Log.i(TAG, "تنظيف: " + lastResult);
        return lastResult;
    }

    /** يحذف كل ملف أقدم من olderThan تحت dir (بما فيها المجلدات الفرعية)، ويزيل المجلدات الفرعية الفارغة بعدها */
    private static long[] wipeOld(File dir, long olderThan) {
        long files = 0, bytes = 0;
        File[] list = dir.listFiles();
        if (list != null) for (File f : list) {
            if (f.isDirectory()) {
                long[] sub = wipeOld(f, olderThan);
                files += sub[0]; bytes += sub[1];
                f.delete(); // ينجح فقط إن أصبح المجلد فارغاً تماماً
            } else if (f.lastModified() < olderThan) {
                long len = f.length();
                if (f.delete()) { files++; bytes += len; }
            }
        }
        return new long[]{files, bytes};
    }

    private static SharedPreferences prefs() { return app.getSharedPreferences("Housekeeper", Context.MODE_PRIVATE); }
}
