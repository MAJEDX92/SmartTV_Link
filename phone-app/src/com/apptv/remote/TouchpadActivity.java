package com.apptv.remote;

import android.app.Activity;
import android.os.Bundle;
import android.view.MotionEvent;

/** لوحة لمس: إصبع لتحريك المؤشر، نقرة للضغط، إصبعان للتمرير. */
public class TouchpadActivity extends BaseActivity {
    private String base;
    private float lastX, lastY, downX, downY, accX, accY;
    private long downTime, lastSend;
    private boolean twoFingers;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_touchpad);
        Ui.header(this, "لوحة اللمس", "مؤشر أحمر يظهر على التلفاز");
        base = Net.base(this) + "mouse?";

        findViewById(R.id.btnClick).setOnClickListener(v -> { Ui.haptic(v); send("click=1"); });
        findViewById(R.id.btnTvBack).setOnClickListener(v -> { Ui.haptic(v); Net.send(this, Net.base(this) + "key?v=BACK"); });

        findViewById(R.id.touchPad).setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = downX = e.getX(); lastY = downY = e.getY();
                    downTime = System.currentTimeMillis(); twoFingers = false; accX = accY = 0;
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    twoFingers = true; lastX = e.getX(); lastY = e.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getX() - lastX, dy = e.getY() - lastY;
                    lastX = e.getX(); lastY = e.getY();
                    accX += dx * 1.8f; accY += dy * 1.8f;
                    long now = System.currentTimeMillis();
                    if (now - lastSend > 40 && (Math.abs(accX) >= 1 || Math.abs(accY) >= 1)) {
                        lastSend = now;
                        send(twoFingers ? "scroll=" + (int) accY : "dx=" + (int) accX + "&dy=" + (int) accY);
                        accX = accY = 0;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    boolean tap = !twoFingers && System.currentTimeMillis() - downTime < 250
                            && Math.abs(e.getX() - downX) < 20 && Math.abs(e.getY() - downY) < 20;
                    if (tap) { Ui.haptic(v); send("click=1"); }
                    break;
            }
            return true;
        });
    }

    @Override protected void onResume() { super.onResume(); send("show=true"); }
    @Override protected void onPause() { super.onPause(); send("show=false"); }

    private void send(String q) { Net.send(this, base + q); }
}
