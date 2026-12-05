package com.apptv.remote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** الرسم بالإصبع ويظهر على التلفاز مباشرة (اللوحة بنسبة 16:9 مثل الشاشة). */
public class DrawActivity extends BaseActivity {
    private static final int[] COLORS = {0xFFFFFFFF, 0xFFEF4444, 0xFFFACC15, 0xFF22D3EE, 0xFF4ADE80, 0xFFF472B6};
    private int color = COLORS[0];
    private int width = 6;
    private boolean board = false;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(); // بالترتيب
    private Pad pad;
    private final List<View> dots = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding((int) (12 * d), (int) (12 * d), (int) (12 * d), (int) (12 * d));

        // اللوحة
        FrameLayout holder = new FrameLayout(this);
        pad = new Pad(this);
        pad.setBackgroundResource(R.drawable.bg_glass);
        holder.addView(pad, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.addView(holder, new LinearLayout.LayoutParams(0, -1, 1f));

        // الأدوات
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);
        tools.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams((int) (56 * d), -1);
        tlp.setMarginStart((int) (10 * d));
        root.addView(tools, tlp);

        for (final int c : COLORS) {
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c);
            dot.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (30 * d), (int) (30 * d));
            lp.setMargins(0, (int) (5 * d), 0, (int) (5 * d));
            dot.setOnClickListener(v -> { color = c; markDot(); });
            tools.addView(dot, lp);
            dots.add(dot);
        }
        tool(tools, R.drawable.ic_brush, v -> {
            width = width == 6 ? 14 : width == 14 ? 3 : 6;
            Net.toast(this, width == 3 ? "خط رفيع" : width == 6 ? "خط متوسط" : "خط عريض");
        });
        tool(tools, R.drawable.ic_undo, v -> { pad.undo(); send("cast/undo"); });
        tool(tools, R.drawable.ic_refresh, v -> { pad.clear(); send("cast/clear"); });
        tool(tools, R.drawable.ic_screen, v -> {
            board = !board;
            send("cast/board?v=" + (board ? 1 : 0));
            Net.toast(this, board ? "خلفية سوداء" : "فوق ما يُعرض على التلفاز");
        });
        tool(tools, R.drawable.ic_close, v -> { send("cast/close"); finish(); });

        setContentView(root);
        markDot();
        send("cast/board?v=0");
    }

    private void tool(LinearLayout parent, int icon, View.OnClickListener l) {
        float d = getResources().getDisplayMetrics().density;
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setBackgroundResource(R.drawable.bg_glass_circle);
        b.setPadding((int) (11 * d), (int) (11 * d), (int) (11 * d), (int) (11 * d));
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (44 * d), (int) (44 * d));
        lp.setMargins(0, (int) (6 * d), 0, 0);
        parent.addView(b, lp);
    }

    private void markDot() {
        for (int i = 0; i < dots.size(); i++) {
            boolean on = COLORS[i] == color;
            dots.get(i).setScaleX(on ? 1.25f : 0.9f);
            dots.get(i).setScaleY(on ? 1.25f : 0.9f);
            dots.get(i).setAlpha(on ? 1f : 0.6f);
        }
    }

    private void send(final String path) {
        final String url = Net.base(this) + path;
        sender.submit(() -> {
            java.net.HttpURLConnection c = null;
            try { c = Net.open(this, url); c.getResponseCode(); } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
        });
    }

    @Override protected void onDestroy() { super.onDestroy(); sender.shutdown(); }

    /** لوحة الرسم المحلية: ترسل النقاط مجمّعة كل 40ms */
    private class Pad extends View {
        private final List<Path> paths = new ArrayList<>();
        private final List<Paint> paints = new ArrayList<>();
        private final StringBuilder buf = new StringBuilder();
        private boolean fresh;
        private long lastFlush;

        Pad(Context c) { super(c); }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
            if (w * 9 > h * 16) w = h * 16 / 9; else h = w * 9 / 16;
            setMeasuredDimension(w, h);
        }

        void undo() { if (!paths.isEmpty()) { paths.remove(paths.size() - 1); paints.remove(paints.size() - 1); invalidate(); } }
        void clear() { paths.clear(); paints.clear(); invalidate(); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = Math.max(0, Math.min(1, e.getX() / getWidth())), y = Math.max(0, Math.min(1, e.getY() / getHeight()));
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    buf.setLength(0);
                    Path p = new Path(); p.moveTo(e.getX(), e.getY());
                    Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
                    pt.setStyle(Paint.Style.STROKE); pt.setStrokeCap(Paint.Cap.ROUND); pt.setStrokeJoin(Paint.Join.ROUND);
                    pt.setColor(color); pt.setStrokeWidth(Math.max(2f, width * getWidth() / 1000f));
                    paths.add(p); paints.add(pt);
                    fresh = true;
                    point(x, y);
                    break;
                }
                case MotionEvent.ACTION_MOVE:
                    if (!paths.isEmpty()) paths.get(paths.size() - 1).lineTo(e.getX(), e.getY());
                    point(x, y);
                    if (System.currentTimeMillis() - lastFlush > 40) flush();
                    break;
                case MotionEvent.ACTION_UP:
                    flush();
                    buf.setLength(0);
                    break;
            }
            invalidate();
            return true;
        }

        private void point(float x, float y) {
            if (buf.length() > 0) buf.append(';');
            buf.append(String.format(Locale.US, "%.4f,%.4f", x, y));
        }

        private void flush() {
            lastFlush = System.currentTimeMillis();
            if (buf.length() == 0) return;
            String hex = String.format(Locale.US, "%06X", color & 0xFFFFFF);
            send("cast/draw?c=" + hex + "&w=" + width + "&n=" + (fresh ? 1 : 0) + "&p=" + Net.q(buf.toString()));
            // نُكمل الخط من آخر نقطة حتى لا ينقطع
            String last = buf.substring(buf.lastIndexOf(";") + 1);
            buf.setLength(0);
            buf.append(last);
            fresh = false;
        }

        @Override protected void onDraw(Canvas c) {
            if (board) c.drawColor(Color.BLACK);
            for (int i = 0; i < paths.size(); i++) c.drawPath(paths.get(i), paints.get(i));
        }
    }
}
