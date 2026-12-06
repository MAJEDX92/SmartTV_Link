package com.apptv.m92;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * خلفية متحركة خفيفة الموارد خلف الشاشة الرئيسية. ستة أنماط:
 *  - توهّج (انجراف/نبض): كُرتان لونيتان من ألوان الثيم.
 *  - طبيعية (سماء/بحر/أزهار): مشاهد مرسومة إجرائياً بالكامل بـ Canvas - لا ملفات فيديو أو صور،
 *    فتبقى خفيفة جداً. كلها بمعدل ~12 إطاراً/ثانية، وتتوقف فوراً عند الإيقاف أو مغادرة الشاشة.
 */
public class AnimatedBg extends View {
    private static final long FRAME_MS = 80; // ~12fps
    private long t0;
    private boolean running;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float[] seedX, seedY, seedR, seedSpd; // جسيمات (نجوم/بتلات)

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!running) return;
            invalidate();
            if (AnimBg.mode(getContext()) == AnimBg.OFF) { running = false; return; }
            postDelayed(this, FRAME_MS);
        }
    };

    public AnimatedBg(Context c, AttributeSet a) {
        super(c, a);
        setWillNotDraw(false);
    }

    void start() {
        if (running) return;
        running = true;
        t0 = System.currentTimeMillis();
        post(loop);
    }

    void stop() {
        running = false;
        removeCallbacks(loop);
    }

    private void ensureSeeds(int n) {
        if (seedX != null && seedX.length == n) return;
        seedX = new float[n]; seedY = new float[n]; seedR = new float[n]; seedSpd = new float[n];
        java.util.Random rnd = new java.util.Random(42);
        for (int i = 0; i < n; i++) {
            seedX[i] = rnd.nextFloat();
            seedY[i] = rnd.nextFloat();
            seedR[i] = 0.4f + rnd.nextFloat();
            seedSpd[i] = 0.5f + rnd.nextFloat();
        }
    }

    @Override protected void onDraw(Canvas c) {
        int mode = AnimBg.mode(getContext());
        int w = getWidth(), h = getHeight();
        if (mode == AnimBg.OFF || w == 0 || h == 0) return;
        double sec = (System.currentTimeMillis() - t0) / 1000.0;

        switch (mode) {
            case AnimBg.DRIFT: case AnimBg.PULSE: drawGlow(c, w, h, sec, mode == AnimBg.PULSE); break;
            case AnimBg.SKY: drawSky(c, w, h, sec); break;
            case AnimBg.SEA: drawSea(c, w, h, sec); break;
            case AnimBg.PETALS: drawPetals(c, w, h, sec); break;
        }
    }

    // ---------- توهّج من ألوان الثيم ----------
    private void drawGlow(Canvas c, int w, int h, double sec, boolean pulse) {
        int g1 = attrColor(R.attr.tGlow1), g2 = attrColor(R.attr.tGlow2);
        if (!pulse) {
            blob(c, g1, (float) (w * 0.22 + Math.sin(sec * 0.15) * w * 0.12), (float) (h * 0.18 + Math.cos(sec * 0.12) * h * 0.08), w * 0.42f);
            blob(c, g2, (float) (w * 0.78 + Math.cos(sec * 0.1) * w * 0.12), (float) (h * 0.82 + Math.sin(sec * 0.13) * h * 0.08), w * 0.46f);
        } else {
            float p = (float) (0.85 + 0.15 * Math.sin(sec * 0.6));
            blob(c, g1, w * 0.3f, h * 0.22f, w * 0.4f * p);
            blob(c, g2, w * 0.72f, h * 0.8f, w * 0.44f * (1.7f - p));
        }
    }

    // ---------- سماء: تدرّج يتنفّس + غيوم تنجرف + نجوم خفيفة ----------
    private void drawSky(Canvas c, int w, int h, double sec) {
        float day = (float) (0.5 + 0.5 * Math.sin(sec * 0.05)); // دورة نهار/ليل بطيئة جداً
        int top = blend(0xFF0B1026, 0xFF2E6FB7, day);
        int bot = blend(0xFF243B6B, 0xFF9AD0F0, day);
        paint.setShader(new LinearGradient(0, 0, 0, h, top, bot, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // نجوم تظهر ليلاً فقط
        if (day < 0.5f) {
            ensureSeeds(60);
            paint.setColor(Color.argb((int) ((0.5f - day) * 2 * 150), 255, 255, 255));
            for (int i = 0; i < 60; i++) {
                float tw = (float) (0.6 + 0.4 * Math.sin(sec * seedSpd[i] * 2 + i));
                c.drawCircle(seedX[i] * w, seedY[i] * h * 0.6f, seedR[i] * 1.6f * tw, paint);
            }
        }
        // غيوم ناعمة تنجرف أفقياً
        paint.setColor(Color.argb((int) (60 + 60 * day), 255, 255, 255));
        for (int i = 0; i < 4; i++) {
            float cx = (float) (((sec * (8 + i * 4) + i * w * 0.3) % (w + 300)) - 150);
            float cy = h * (0.12f + i * 0.09f);
            cloud(c, cx, cy, w * (0.10f + i * 0.015f));
        }
    }

    private void cloud(Canvas c, float cx, float cy, float r) {
        c.drawCircle(cx, cy, r, paint);
        c.drawCircle(cx + r * 0.9f, cy + r * 0.2f, r * 0.75f, paint);
        c.drawCircle(cx - r * 0.9f, cy + r * 0.2f, r * 0.7f, paint);
        c.drawCircle(cx + r * 0.2f, cy - r * 0.4f, r * 0.7f, paint);
    }

    // ---------- بحر: تدرّج أزرق + أمواج جيبية متحركة ----------
    private void drawSea(Canvas c, int w, int h, double sec) {
        paint.setShader(new LinearGradient(0, 0, 0, h, 0xFF0A2540, 0xFF1B7FA8, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        int[] cols = {0x33FFFFFF, 0x2A8FE3FF, 0x22FFFFFF, 0x1A6FD0F0};
        for (int layer = 0; layer < 4; layer++) {
            paint.setColor(cols[layer]);
            path.reset();
            float base = h * (0.45f + layer * 0.14f);
            float amp = h * (0.03f + layer * 0.012f);
            float len = w / (1.2f + layer * 0.5f);
            float ph = (float) (sec * (0.6 + layer * 0.35));
            path.moveTo(0, h);
            path.lineTo(0, base);
            for (float x = 0; x <= w; x += 12) {
                float y = base + (float) (Math.sin(x / len * Math.PI * 2 + ph) * amp);
                path.lineTo(x, y);
            }
            path.lineTo(w, h);
            path.close();
            c.drawPath(path, paint);
        }
    }

    // ---------- أزهار: بتلات وردية تتساقط وتتمايل ----------
    private void drawPetals(Canvas c, int w, int h, double sec) {
        paint.setShader(new LinearGradient(0, 0, 0, h, 0xFF2A1430, 0xFF5A2A4A, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        ensureSeeds(28);
        int[] tints = {0xCCFFC1D9, 0xCCFF9EC4, 0xCCFFD9A8, 0xCCE7B8FF};
        for (int i = 0; i < 28; i++) {
            float fall = (float) (((sec * seedSpd[i] * 0.06 + seedY[i]) % 1.0));
            float y = fall * (h + 40) - 20;
            float sway = (float) (Math.sin(sec * seedSpd[i] + i) * w * 0.04);
            float x = seedX[i] * w + sway;
            float r = seedR[i] * 9 + 5;
            paint.setColor(tints[i % tints.length]);
            petal(c, x, y, r, (float) (sec * seedSpd[i] + i));
        }
    }

    private void petal(Canvas c, float cx, float cy, float r, float rot) {
        c.save();
        c.rotate((float) Math.toDegrees(rot), cx, cy);
        path.reset();
        path.moveTo(cx, cy - r);
        path.quadTo(cx + r, cy - r * 0.2f, cx, cy + r);
        path.quadTo(cx - r, cy - r * 0.2f, cx, cy - r);
        path.close();
        c.drawPath(path, paint);
        c.restore();
    }

    private void blob(Canvas c, int color, float cx, float cy, float r) {
        if (r < 1) return;
        paint.setShader(new RadialGradient(cx, cy, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    private static int blend(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private int attrColor(int id) {
        TypedValue tv = new TypedValue();
        getContext().getTheme().resolveAttribute(id, tv, true);
        return tv.data;
    }
}
