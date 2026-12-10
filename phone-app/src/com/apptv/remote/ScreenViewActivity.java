package com.apptv.remote;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import java.util.Timer;
import java.util.TimerTask;

public class ScreenViewActivity extends Activity {
    private ImageView img;
    private Timer timer;
    private String ip;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_screen);
        ip = getIntent().getStringExtra("ip");
        img = findViewById(R.id.screenImg);

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });

        timer = new Timer();
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                fetch();
            }
        }, 0, 1200);
    }

    private void fetch() {
        final Bitmap bmp = RemoteClient.fetchScreenshot(ip);
        if (bmp != null) {
            runOnUiThread(new Runnable() {
                public void run() {
                    img.setImageBitmap(bmp);
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timer != null) timer.cancel();
    }
}
