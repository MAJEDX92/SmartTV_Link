package com.apptv.remote;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.widget.ImageView;

import java.net.HttpURLConnection;

/** يعرض شاشة التلفاز مع أزرار تنقل سريعة أسفلها. */
public class ScreenViewActivity extends Activity {
    private ImageView img;
    private volatile boolean running;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_screen);
        Ui.header(this, "شاشة التلفاز", Net.ip(this));
        img = findViewById(R.id.screenImg);
        if (Net.prefs(this).getBoolean("screen_on", true)) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        key(R.id.sBack, "BACK"); key(R.id.sLeft, "LEFT"); key(R.id.sUp, "UP");
        key(R.id.sOk, "OK"); key(R.id.sDown, "DOWN"); key(R.id.sRight, "RIGHT");
    }

    private void key(int id, final String k) {
        findViewById(id).setOnClickListener(v -> { Ui.haptic(v); Net.send(this, Net.base(this) + "key?v=" + k); });
    }

    @Override protected void onResume() {
        super.onResume();
        running = true;
        new Thread(this::loop).start();
    }

    @Override protected void onPause() { super.onPause(); running = false; }

    private void loop() {
        boolean warned = false;
        int failures = 0;
        while (running) {
            HttpURLConnection c = null;
            try {
                c = Net.open(this, Net.base(this) + "screenshot");
                int code = c.getResponseCode();
                if (code == 401) { Net.askPin(this); running = false; break; }
                String type = c.getContentType();
                if (type != null && type.startsWith("image/")) {
                    final Bitmap bmp = BitmapFactory.decodeStream(c.getInputStream());
                    if (bmp != null) runOnUiThread(() -> img.setImageBitmap(bmp));
                    failures = 0;
                    if (warned) { warned = false; runOnUiThread(() -> Ui.subtitle(this, "مباشر · " + Net.ip(this))); }
                } else {
                    String body = Net.readAll(c.getInputStream()).trim();
                    if (!warned && "NO_ACCESS".equals(body)) {
                        warned = true;
                        runOnUiThread(() -> Ui.subtitle(this, "فعّل «خدمة التحكم» من إعدادات تطبيق التلفاز"));
                    } else if (!warned) {
                        warned = true;
                        runOnUiThread(() -> Ui.subtitle(this, "جاري تشغيل العرض..."));
                    }
                }
            } catch (Exception e) {
                if (++failures == 3) Net.toast(this, "تعذر الاتصال بالتلفاز");
            } finally {
                if (c != null) c.disconnect();
            }
            try { Thread.sleep(failures > 0 ? 1500 : warned ? 600 : 60); } catch (InterruptedException e) { return; }
        }
    }
}
