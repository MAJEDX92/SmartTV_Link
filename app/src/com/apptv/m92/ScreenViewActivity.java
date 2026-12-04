package com.apptv.m92;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Timer;
import java.util.TimerTask;
public class ScreenViewActivity extends Activity {
    private ImageView img;
    private Timer timer;
    private String ip;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_screen);
        ip = getIntent().getStringExtra("ip");
        img = findViewById(R.id.screenImg);
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        timer = new Timer();
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override public void run() { fetch(); }
        }, 0, 1000);
    }
    private void fetch() {
        try {
            URL u = new URL("http://" + ip + ":8080/screenshot");
            HttpURLConnection c = (HttpURLConnection) u.openConnection(); c.setConnectTimeout(3000);
            InputStream is = c.getInputStream();
            final Bitmap bmp = BitmapFactory.decodeStream(is);
            runOnUiThread(new Runnable() { public void run() { if (bmp != null) img.setImageBitmap(bmp); } });
        } catch (Exception e) { }
    }
    @Override protected void onDestroy() { super.onDestroy(); if (timer != null) timer.cancel(); }
}
