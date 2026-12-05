package com.apptv.remote;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Switch;
import android.widget.TextView;

public class SettingsActivity extends Activity {
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        Ui.header(this, "الإعدادات", null);
        prefs = Net.prefs(this);
        toggle(R.id.swVolKeys, "vol_keys");
        toggle(R.id.swVibrate, "vibrate");
        findViewById(R.id.btnPin).setOnClickListener(v -> Net.askPin(this));
    }

    @Override protected void onResume() {
        super.onResume();
        // يتحدث بعد إغلاق نافذة الرمز
        getWindow().getDecorView().postDelayed(this::showPin, 300);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) showPin();
    }

    private void showPin() {
        String pin = Net.pin(this);
        ((TextView) findViewById(R.id.pinText)).setText(pin.isEmpty() ? "لم يتم إدخال رمز بعد" : "الرمز المحفوظ: " + pin);
    }

    private void toggle(int id, final String key) {
        Switch s = findViewById(id);
        s.setChecked(prefs.getBoolean(key, true));
        s.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(key, on).apply());
    }
}
