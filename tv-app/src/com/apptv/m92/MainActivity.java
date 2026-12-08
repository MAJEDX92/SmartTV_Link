


package com.apptv.m92;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.graphics.Color;
import android.view.Gravity;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        // واجهة بسيطة
        TextView tv = new TextView(this);
        tv.setText("TV Server\nIP: 192.168.8.15\n\nالخادم يعمل الآن...");
        tv.setTextSize(24);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setBackgroundColor(Color.parseColor("#1E1E1E"));
        setContentView(tv);

        // تشغيل الخادم فوراً بمجرد فتح التطبيق
        startForegroundService(new Intent(this, ServerService.class));
    }
}

