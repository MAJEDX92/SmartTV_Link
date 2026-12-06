package com.apptv.m92;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** قسم الثيمات: بطاقات معاينة لكل ثيم + ألوان إطار البطاقات. */
final class ThemePicker {
    private ThemePicker() {}

    interface Changed { void changed(int theme, int frame); }

    static View build(final Activity a, final Changed onChange) {
        final float d = a.getResources().getDisplayMetrics().density;
        final int accent = attr(a, R.attr.tAccA), stroke = attr(a, R.attr.tStroke), glass = attr(a, R.attr.tGlassA),
                  text = attr(a, R.attr.tText), text2 = attr(a, R.attr.tText2), title = attr(a, R.attr.tTitle);
        final int cur = Themes.index(a), curFrame = Themes.frame(a);

        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        root.addView(heading(a, "الثيم", title, d));
        LinearLayout row = null;
        for (int i = 0; i < Themes.IDS.length; i++) {
            if (i % 3 == 0) { row = new LinearLayout(a); row.setOrientation(LinearLayout.HORIZONTAL); root.addView(row); }
            final int idx = i;
            boolean sel = i == cur;
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            int p = (int) (8 * d);
            card.setPadding(p, p, p, (int) (12 * d));
            card.setFocusable(true);
            card.setClickable(true);
            card.setBackground(states(sel ? accent : stroke, glass, accent, sel ? 2.5f : 1.3f, 20, d));

            // المعاينة المصغّرة
            FrameLayout prev = new FrameLayout(a);
            int[] c = Themes.PREVIEW[i];
            prev.setBackground(round(c[0], 0, 0, 14, d));
            View pill = new View(a);
            pill.setBackground(round(c[1], c[2], 1.2f, 50, d));
            FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-1, (int) (26 * d), Gravity.CENTER);
            pl.setMargins((int) (14 * d), 0, (int) (14 * d), 0);
            prev.addView(pill, pl);
            View dot = new View(a);
            dot.setBackground(round(c[3], 0, 0, 50, d));
            FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams((int) (13 * d), (int) (13 * d), Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            dl.rightMargin = (int) (21 * d);
            prev.addView(dot, dl);
            if (sel) {
                TextView check = new TextView(a);
                check.setText("✓");
                check.setTextColor(accent);
                check.setTextSize(15);
                check.setTypeface(Typeface.DEFAULT_BOLD);
                FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
                cl.setMargins((int) (8 * d), (int) (4 * d), 0, 0);
                prev.addView(check, cl);
            }
            card.addView(prev, new LinearLayout.LayoutParams(-1, (int) (62 * d)));

            TextView label = new TextView(a);
            label.setText(Themes.NAMES[i]);
            label.setTextColor(sel ? accent : text);
            label.setTextSize(13);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, (int) (10 * d), 0, 0);
            card.addView(label);

            card.setOnClickListener(v -> { Themes.set(a, idx); onChange.changed(idx, Themes.frame(a)); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins((int) (5 * d), (int) (5 * d), (int) (5 * d), (int) (5 * d));
            row.addView(card, lp);
        }
        fill(a, row, 3 - Themes.IDS.length % 3, d);

        root.addView(heading(a, "إطار البطاقات", title, d));
        row = null;
        for (int i = 0; i < Themes.FRAMES.length; i++) {
            if (i % 3 == 0) { row = new LinearLayout(a); row.setOrientation(LinearLayout.HORIZONTAL); root.addView(row); }
            final int idx = i;
            boolean sel = i == curFrame;
            int fc = Themes.FRAME_COLORS[i];
            LinearLayout chip = new LinearLayout(a);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER);
            chip.setFocusable(true);
            chip.setClickable(true);
            int fill = sel ? ((fc & 0x00FFFFFF) | 0x40000000) : glass;
            chip.setBackground(states(sel ? fc : stroke, fill, accent, sel ? 2f : 1.3f, 50, d));
            View dot = new View(a);
            dot.setBackground(round(fc, 0, 0, 50, d));
            chip.addView(dot, new LinearLayout.LayoutParams((int) (14 * d), (int) (14 * d)));
            TextView label = new TextView(a);
            label.setText(Themes.FRAME_NAMES[i]);
            label.setTextColor(text);
            label.setTextSize(14);
            label.setPadding((int) (10 * d), 0, 0, 0);
            chip.addView(label);
            chip.setOnClickListener(v -> { Themes.setFrame(a, idx); onChange.changed(Themes.index(a), idx); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (50 * d), 1f);
            lp.setMargins((int) (5 * d), (int) (5 * d), (int) (5 * d), (int) (5 * d));
            row.addView(chip, lp);
        }

        root.addView(heading(a, "قالب البطاقات", title, d));
        row = null;
        int curCard = Themes.cardStyle(a);
        for (int i = 0; i < Themes.CARD_STYLES.length; i++) {
            if (i % 3 == 0) { row = new LinearLayout(a); row.setOrientation(LinearLayout.HORIZONTAL); root.addView(row); }
            final int idx = i;
            boolean sel = i == curCard;
            LinearLayout chip = new LinearLayout(a);
            chip.setGravity(Gravity.CENTER);
            chip.setFocusable(true);
            chip.setClickable(true);
            int fill = sel ? ((accent & 0x00FFFFFF) | 0x40000000) : glass;
            chip.setBackground(states(sel ? accent : stroke, fill, accent, sel ? 2f : 1.3f, i == 2 ? 28 : i == 1 ? 8 : 18, d));
            TextView label = new TextView(a);
            label.setText(Themes.CARD_NAMES[i]);
            label.setTextColor(sel ? accent : text);
            label.setTextSize(13);
            chip.addView(label);
            chip.setOnClickListener(v -> { Themes.setCardStyle(a, idx); onChange.changed(Themes.index(a), Themes.frame(a)); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (48 * d), 1f);
            lp.setMargins((int) (5 * d), (int) (5 * d), (int) (5 * d), (int) (5 * d));
            row.addView(chip, lp);
        }

        root.addView(heading(a, "الخلفية المتحركة", title, d));
        row = null;
        int curAnim = AnimBg.mode(a);
        for (int i = 0; i < AnimBg.NAMES.length; i++) {
            if (i % 3 == 0) { row = new LinearLayout(a); row.setOrientation(LinearLayout.HORIZONTAL); root.addView(row); }
            final int idx = i;
            boolean sel = i == curAnim;
            LinearLayout chip = new LinearLayout(a);
            chip.setGravity(Gravity.CENTER);
            chip.setFocusable(true);
            chip.setClickable(true);
            int fill = sel ? ((accent & 0x00FFFFFF) | 0x40000000) : glass;
            chip.setBackground(states(sel ? accent : stroke, fill, accent, sel ? 2f : 1.3f, 50, d));
            TextView label = new TextView(a);
            label.setText(AnimBg.NAMES[i]);
            label.setTextColor(sel ? accent : text);
            label.setTextSize(13);
            chip.addView(label);
            chip.setOnClickListener(v -> AnimBg.set(a, idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (46 * d), 1f);
            lp.setMargins((int) (5 * d), (int) (5 * d), (int) (5 * d), (int) (5 * d));
            row.addView(chip, lp);
        }

        TextView now = new TextView(a);
        now.setText("الثيم الحالي: " + Themes.NAMES[cur] + (curFrame > 0 ? " · إطار " + Themes.FRAME_NAMES[curFrame] : "")
            + " · " + Themes.CARD_NAMES[curCard] + " · خلفية: " + AnimBg.NAMES[curAnim]);
        now.setTextColor(text2);
        now.setTextSize(13);
        now.setPadding((int) (6 * d), (int) (12 * d), (int) (6 * d), (int) (4 * d));
        root.addView(now);
        return root;
    }

    private static TextView heading(Activity a, String s, int color, float d) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding((int) (6 * d), (int) (12 * d), (int) (6 * d), (int) (8 * d));
        return t;
    }

    private static void fill(Activity a, LinearLayout row, int n, float d) {
        if (row == null || n == 3) return;
        for (int i = 0; i < n; i++) {
            View v = new View(a);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.setMargins((int) (5 * d), 0, (int) (5 * d), 0);
            row.addView(v, lp);
        }
    }

    private static GradientDrawable round(int color, int strokeColor, float strokeDp, float radiusDp, float d) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * d);
        if (strokeDp > 0) g.setStroke((int) (strokeDp * d), strokeColor);
        return g;
    }

    /** خلفية مع حالة التركيز (للتنقل بالريموت على التلفاز) */
    private static StateListDrawable states(int strokeColor, int fillColor, int focusColor, float strokeDp, float radiusDp, float d) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(fillColor, focusColor, 3f, radiusDp, d));
        s.addState(new int[]{android.R.attr.state_pressed}, round(fillColor, focusColor, 2.5f, radiusDp, d));
        s.addState(new int[]{}, round(fillColor, strokeColor, strokeDp, radiusDp, d));
        return s;
    }

    static int attr(Activity a, int id) {
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(id, tv, true);
        return tv.data;
    }
}
