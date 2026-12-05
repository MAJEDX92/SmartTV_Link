package com.apptv.remote;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import java.net.HttpURLConnection;
import java.net.URL;

/** يعرض شاشة التلفاز: يطلب صورة جديدة بعد وصول السابقة (بدون تراكم طلبات). */
public class ScreenViewActivity extends Activity {
    private ImageView img;
    private String ip;
    private volatile boolean running;
    private int failures;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_screen);
        ip = getIntent().getStringExtra("ip");
        img = findViewById(R.id.screenImg);
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
    }

    @Override protected void onResume() {
        super.onResume();
        running = true; failures = 0;
        new Thread(new Runnable() { public void run() { loop(); } }).start();
    }

    @Override protected void onPause() { super.onPause(); running = false; }

    private void loop() {
        boolean warned = false;
        while (running) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("http://" + ip + ":8080/screenshot").openConnection();
                c.setConnectTimeout(3000); c.setReadTimeout(5000);
                String type = c.getContentType();
                if (type != null && type.startsWith("image/")) {
                    final Bitmap bmp = BitmapFactory.decodeStream(c.getInputStream());
                    if (bmp != null) runOnUiThread(new Runnable() { public void run() { img.setImageBitmap(bmp); } });
                    failures = 0;
                } else if (!warned) {
                    warned = true;
                    toast("البث غير مفعّل. اضغط \"بث الشاشة\" في تطبيق التلفاز");
                }
            } catch (Exception e) {
                if (++failures == 3) toast("تعذر الاتصال بالتلفاز");
            } finally {
                if (c != null) c.disconnect();
            }
            try { Thread.sleep(failures > 0 ? 1500 : 150); } catch (InterruptedException e) { return; }
        }
    }

    private void toast(final String m) {
        runOnUiThread(new Runnable() { public void run() { Toast.makeText(ScreenViewActivity.this, m, Toast.LENGTH_LONG).show(); } });
    }
}
