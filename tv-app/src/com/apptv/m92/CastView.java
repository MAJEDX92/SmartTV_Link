package com.apptv.m92;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * لوحة العرض على التلفاز: رسم مباشر من الجوال ونص كبير.
 * الإحداثيات تصل نسبية (0..1) فتتطابق مع أي دقة شاشة. لا شيء يُحفظ.
 */
public class CastView extends View {
    public static volatile CastView current;

    private static final class Stroke {
        final int color; final float width;
        float[] pts = new float[64]; int n;
        Stroke(int color, float width) { this.color = color; this.width = width; }
        void add(float x, float y) {
            if (n + 2 > pts.length) { float[] p = new float[pts.length * 2]; System.arraycopy(pts, 0, p, 0, n); pts = p; }
            pts[n++] = x; pts[n++] = y;
        }
    }

    private final List<Stroke> strokes = new ArrayList<>();
    private String text;
    private float textSp = 56;
    private boolean board;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public CastView(Context c) {
        super(c);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        card.setColor(0xD90B0B0C);
        tp.setColor(Color.WHITE);
        tp.setFakeBoldText(true);
    }

    /** نقاط جديدة؛ newStroke تبدأ خطاً جديداً */
    public void addPoints(float[] xy, int color, float width, boolean newStroke) {
        Stroke s = newStroke || strokes.isEmpty() ? null : strokes.get(strokes.size() - 1);
        if (s == null) { s = new Stroke(color, width); strokes.add(s); }
        for (int i = 0; i + 1 < xy.length; i += 2) s.add(xy[i], xy[i + 1]);
        invalidate();
    }

    public void undo() { if (!strokes.isEmpty()) strokes.remove(strokes.size() - 1); invalidate(); }
    public void clear() { strokes.clear(); text = null; invalidate(); }
    public void setBoard(boolean b) { board = b; invalidate(); }
    public void setText(String t, float sp) { text = t == null || t.trim().isEmpty() ? null : t; textSp = sp; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (board) c.drawColor(0xFF0B0B0C);

        for (Stroke s : strokes) {
            paint.setColor(s.color);
            paint.setStrokeWidth(Math.max(2f, s.width * w / 1000f));
            path.reset();
            if (s.n < 2) continue;
            path.moveTo(s.pts[0] * w, s.pts[1] * h);
            if (s.n == 2) path.lineTo(s.pts[0] * w + 0.1f, s.pts[1] * h);
            for (int i = 2; i + 1 < s.n; i += 2) {
                float px = s.pts[i - 2] * w, py = s.pts[i - 1] * h, x = s.pts[i] * w, y = s.pts[i + 1] * h;
                path.quadTo(px, py, (px + x) / 2, (py + y) / 2);
            }
            path.lineTo(s.pts[s.n - 2] * w, s.pts[s.n - 1] * h);
            c.drawPath(path, paint);
        }

        if (text != null) {
            tp.setTextSize(textSp * getResources().getDisplayMetrics().scaledDensity);
            int maxW = (int) (w * 0.8f);
            StaticLayout lay = StaticLayout.Builder.obtain(text, 0, text.length(), tp, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0, 1.15f).build();
            float pad = 48 * getResources().getDisplayMetrics().density;
            float lw = 0;
            for (int i = 0; i < lay.getLineCount(); i++) lw = Math.max(lw, lay.getLineWidth(i));
            float left = (w - lw) / 2f - pad, top = (h - lay.getHeight()) / 2f - pad * 0.7f;
            RectF r = new RectF(left, top, left + lw + pad * 2, top + lay.getHeight() + pad * 1.4f);
            if (!board) c.drawRoundRect(r, pad, pad, card);
            c.save();
            c.translate((w - maxW) / 2f, (h - lay.getHeight()) / 2f);
            lay.draw(c);
            c.restore();
        }
    }
}
