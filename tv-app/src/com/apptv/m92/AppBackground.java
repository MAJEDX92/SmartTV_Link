package com.apptv.m92;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;

import java.io.File;

/**
 * خلفية مخصصة خلف واجهة تطبيق التلفاز كلها (ترسلها Remote M92). تبقى على التلفاز بين
 * عمليات التشغيل، ولا تُحذف مع «حذف كل الملفات». طبقة لون شفافة فوقها تحافظ على وضوح النص.
 */
final class AppBackground {
    private static volatile Bitmap cached;
    private static volatile boolean loaded;

    private AppBackground() {}

    static File file(Context c) { return new File(c.getFilesDir(), "background.jpg"); }

    /** يُستدعى بعد استقبال صورة جديدة: يفرغ الذاكرة المؤقتة فتُعاد القراءة في الشاشة التالية. */
    static void reload(Context c) { cached = null; loaded = false; }

    static void clear(Context c) { file(c).delete(); cached = null; loaded = false; }

    /** يضع الخلفية (إن وُجدت) خلف نافذة هذه الشاشة، فوق تدرّج الثيم المعتاد مباشرة. */
    static void apply(android.app.Activity a) {
        Bitmap b = bitmap(a);
        if (b == null) return;
        Drawable base = new BitmapDrawable(a.getResources(), b);
        Drawable tint = new ColorDrawable(Color.argb(140, 0, 0, 0));
        a.getWindow().setBackgroundDrawable(new LayerDrawable(new Drawable[]{base, tint}));
    }

    private static synchronized Bitmap bitmap(Context c) {
        if (loaded) return cached;
        loaded = true;
        File f = file(c);
        if (!f.exists()) return null;
        try {
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            o.inSampleSize = 1;
            while (o.outWidth / o.inSampleSize > dm.widthPixels * 1.5f) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            cached = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        } catch (Throwable t) { cached = null; }
        return cached;
    }
}
