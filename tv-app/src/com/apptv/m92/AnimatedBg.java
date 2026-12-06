package com.apptv.m92;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * خلفية متحركة خفيفة الموارد خلف الشاشة الرئيسية: توهجان لونيان ناعمان (من ألوان الثيم الحالي
 * نفسها) ينجرفان أو ينبضان ببطء شديد، مرسومان بـ Canvas فقط بلا أي صورة أو شيدر ثقيل، وبمعدل
 * منخفض (~12 إطاراً/ثانية يكفي لحركة ناعمة للعين على خلفية ساكنة أصلاً). تتوقف تماماً (start/stop)
 * عند مغادرة الشاشة فلا تستهلك شيئاً في الخلفية، وتُقرأ حالتها (إيقاف/انجراف/نبض) من AnimBg حيّة
 * في كل رسمة، فتتغير فوراً عند العودة من الإعدادات دون الحاجة لإعادة إنشاء الشاشة.
 */
public class AnimatedBg extends View {
    private static final long FRAME_MS = 80; // ~12fps
    private long t0;
    private boolean running;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!running) return;
            invalidate();
            if (AnimBg.mode(getContext()) == AnimBg.OFF) { running = false; return; } // موقوفة: لا داعي لمتابعة الحلقة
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

    @Override protected void onDraw(Canvas c) {
        int mode = AnimBg.mode(getContext());
        int w = getWidth(), h = getHeight();
        if (mode == AnimBg.OFF || w == 0 || h == 0) return;

        double sec = (System.currentTimeMillis() - t0) / 1000.0;
        int g1 = attrColor(R.attr.tGlow1), g2 = attrColor(R.attr.tGlow2);

        if (mode == AnimBg.DRIFT) {
            blob(c, g1, (float) (w * 0.22 + Math.sin(sec * 0.15) * w * 0.12), (float) (h * 0.18 + Math.cos(sec * 0.12) * h * 0.08), w * 0.42f);
            blob(c, g2, (float) (w * 0.78 + Math.cos(sec * 0.1) * w * 0.12), (float) (h * 0.82 + Math.sin(sec * 0.13) * h * 0.08), w * 0.46f);
        } else { // PULSE
            float pulse = (float) (0.85 + 0.15 * Math.sin(sec * 0.6));
            blob(c, g1, w * 0.3f, h * 0.22f, w * 0.4f * pulse);
            blob(c, g2, w * 0.72f, h * 0.8f, w * 0.44f * (1.7f - pulse));
        }
    }

    private void blob(Canvas c, int color, float cx, float cy, float r) {
        if (r < 1) return;
        paint.setShader(new RadialGradient(cx, cy, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
    }

    private int attrColor(int id) {
        TypedValue tv = new TypedValue();
        getContext().getTheme().resolveAttribute(id, tv, true);
        return tv.data;
    }
}
