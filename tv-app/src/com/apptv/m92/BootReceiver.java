package com.apptv.m92;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** يشغّل الخادم تلقائياً بعد تشغيل التلفاز (إذا كان الخيار مفعّلاً). */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (!Pin.prefs(c).getBoolean("autostart", true)) return;
        try {
            Intent si = new Intent(c, ServerService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(si); else c.startService(si);
        } catch (Exception ignored) {}
    }
}
