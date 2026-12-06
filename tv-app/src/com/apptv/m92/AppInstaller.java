package com.apptv.m92;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;

/**
 * يثبّت ملف APK تلقائياً بلا خطوات إضافية: يفتح نافذة التثبيت القياسية، وخدمة التحكم تضغط
 * أزرار المتابعة/التثبيت فيها فور ظهورها. يُستدعى عند وصول ملف APK (تثبيت تلقائي) أو عند فتحه يدوياً.
 */
final class AppInstaller {
    private AppInstaller() {}

    /** حالة آخر عملية تثبيت، ليراها الريموت أو شاشة المكتبة: installing / done / failed / idle */
    public static volatile String lastStatus = "idle";
    public static volatile String lastName = "";

    static void install(Context c, File apk) {
        lastStatus = "installing";
        lastName = apk.getName();
        try {
            Uri uri = SimpleFileProvider.uriFor(apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.confirmInstallDialog();
            // لا نعرف نتيجة التثبيت الفعلية من هنا (Android لا يعيدها لمثبّت خارجي)، فنفترض النجاح بعد مهلة قصيرة
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if ("installing".equals(lastStatus) && lastName.equals(apk.getName())) lastStatus = "done";
            }, 16_000);
        } catch (Exception e) {
            lastStatus = "failed";
        }
    }
}
