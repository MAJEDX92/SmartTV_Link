package com.apptv.m92;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

/**
 * نافذة شفافة مؤقتة لطلب تصريح MediaProjection (البث عالي السلاسة). أندرويد يوجب طلبه من Activity
 * ويعيد طلبه بعد كل إعادة تشغيل للعملية، ولا يمكن حفظه دائماً لتطبيق غير موقّع من المصنّع. لذلك
 * نفتح هذه النافذة وتضغط خدمة التحكم زر "ابدأ الآن/السماح" تلقائياً، فلا يحتاج المستخدم للمس
 * التلفاز. تنتهي النافذة فور الحصول على النتيجة وتسلّم التصريح إلى ScreenCaptureService.
 */
public class MirrorConsentActivity extends Activity {
    private static final int REQ = 61;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (ScreenCaptureService.active) { finish(); return; }
        try {
            MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ);
            // خدمة التحكم تضغط زر الموافقة فور ظهوره
            if (TvAccessibilityService.instance != null) TvAccessibilityService.instance.confirmMirrorDialog();
        } catch (Exception e) {
            finish();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ && res == RESULT_OK && data != null) {
            Intent si = new Intent(this, ScreenCaptureService.class).putExtra("data", data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si); else startService(si);
        }
        finish();
    }

    @Override public void finish() { super.finish(); overridePendingTransition(0, 0); }
}
