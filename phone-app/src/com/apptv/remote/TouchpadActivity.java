package com.apptv.remote;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** لوحة لمس: حرّك إصبعاً لتحريك المؤشر، انقر للضغط، وحرّك إصبعين للتمرير. */
public class TouchpadActivity extends Activity {
    private String base;
    private float lastX, lastY, downX, downY;
    private long downTime;
    private boolean twoFingers;
    private float accX, accY;
    private long lastSend;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        base = "http://" + getIntent().getStringExtra("ip") + ":8080/mouse?";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        TextView pad = new TextView(this);
        pad.setText("حرّك إصبعك لتحريك المؤشر\nانقر مرة للضغط\nإصبعان للتمرير");
        pad.setTextColor(0xFF94A3B8);
        pad.setGravity(Gravity.CENTER);
        pad.setBackgroundColor(0xFF15171C);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.setMargins(24, 24, 24, 12);
        root.addView(pad, lp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button click = new Button(this); click.setText("نقر");
        Button back = new Button(this); back.setText("رجوع");
        row.addView(click, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(back, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row);
        setContentView(root);

        click.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { send("click=1"); } });
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });

        pad.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        lastX = downX = e.getX(); lastY = downY = e.getY();
                        downTime = System.currentTimeMillis(); twoFingers = false; accX = accY = 0;
                        return true;
                    case MotionEvent.ACTION_POINTER_DOWN:
                        twoFingers = true; lastX = e.getX(); lastY = e.getY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getX() - lastX, dy = e.getY() - lastY;
                        lastX = e.getX(); lastY = e.getY();
                        accX += dx * 1.8f; accY += dy * 1.8f;
                        long now = System.currentTimeMillis();
                        if (now - lastSend > 40 && (Math.abs(accX) >= 1 || Math.abs(accY) >= 1)) {
                            lastSend = now;
                            if (twoFingers) send("scroll=" + (int) accY);
                            else send("dx=" + (int) accX + "&dy=" + (int) accY);
                            accX = accY = 0;
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        boolean tap = !twoFingers && System.currentTimeMillis() - downTime < 250
                                && Math.abs(e.getX() - downX) < 20 && Math.abs(e.getY() - downY) < 20;
                        if (tap) send("click=1");
                        return true;
                }
                return true;
            }
        });
    }

    @Override protected void onResume() { super.onResume(); send("show=true"); }
    @Override protected void onPause() { super.onPause(); send("show=false"); }

    private void send(String q) { Net.get(this, base + q, null); }
}
