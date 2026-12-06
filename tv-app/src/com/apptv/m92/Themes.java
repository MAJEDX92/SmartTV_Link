package com.apptv.m92;

import android.content.Context;

/** الثيمات وألوان إطار البطاقات (تُختار من الإعدادات). */
public final class Themes {
    private Themes() {}

    public static final int[] IDS = {
        R.style.AppTheme_GlassBlack, R.style.AppTheme_GlassGray, R.style.AppTheme_PureBlack,
        R.style.AppTheme_Neon, R.style.AppTheme_Light, R.style.AppTheme_Aurora
    };
    public static final String[] NAMES = {"زجاجي أسود", "زجاجي رمادي", "أسود صافي", "نيون عصبي", "زجاجي فاتح", "شفق قطبي"};
    /** ألوان المعاينة: الخلفية، الشريحة، حدّها، النقطة */
    public static final int[][] PREVIEW = {
        {0xFF0E0E10, 0xFF1A1A1D, 0xFF3A3A3F, 0xFF22C55E},
        {0xFF2A2B2F, 0xFF3A3B40, 0xFF55565C, 0xFF22C55E},
        {0xFF000000, 0xFF0A0A0A, 0xFF2A2A2A, 0xFF22C55E},
        {0xFF041510, 0xFF0A2A20, 0xFF1F7A55, 0xFF34F5A0},
        {0xFFEEF0F3, 0xFFFFFFFF, 0xFFE2E5EA, 0xFF16A34A},
        {0xFF101531, 0xFF1B2450, 0xFF2D3A7A, 0xFF22D3EE},
    };

    public static final int[] FRAMES = {0, R.style.FrameGold, R.style.FrameGreen, R.style.FrameSilver, R.style.FrameBlue, R.style.FramePink};
    public static final String[] FRAME_NAMES = {"بدون", "ذهبي", "أخضر", "فضي", "أزرق", "وردي"};
    public static final int[] FRAME_COLORS = {0xFFA1A1AA, 0xFFD4AF37, 0xFF22C55E, 0xFFD4D4D8, 0xFF3B82F6, 0xFFF472B6};

    /** قوالب شكل البطاقة نفسه (الزوايا وسماكة الحدّ) - مستقلة عن ألوان الثيم */
    public static final int[] CARD_STYLES = {0, R.style.CardStyle_Sharp, R.style.CardStyle_Round};
    public static final String[] CARD_NAMES = {"كلاسيكي زجاجي", "حاد عصري", "ناعم دائري"};

    public static int index(Context c) {
        int i = Pin.prefs(c).getInt("theme2", 1); // الافتراضي: زجاجي رمادي
        return i >= 0 && i < IDS.length ? i : 1;
    }

    public static int frame(Context c) {
        int i = Pin.prefs(c).getInt("frame", 0);
        return i >= 0 && i < FRAMES.length ? i : 0;
    }

    public static int cardStyle(Context c) {
        int i = Pin.prefs(c).getInt("cardstyle", 0);
        return i >= 0 && i < CARD_STYLES.length ? i : 0;
    }

    public static int res(Context c) { return IDS[index(c)]; }

    /** يطبّق الثيم ثم لون الإطار ثم قالب شكل البطاقة على سياق */
    public static void apply(Context c, android.content.res.Resources.Theme t) {
        t.applyStyle(res(c), true);
        if (frame(c) > 0) t.applyStyle(FRAMES[frame(c)], true);
        if (cardStyle(c) > 0) t.applyStyle(CARD_STYLES[cardStyle(c)], true);
    }

    public static void set(Context c, int i) {
        if (i >= 0 && i < IDS.length) Pin.prefs(c).edit().putInt("theme2", i).apply();
    }

    public static void setFrame(Context c, int i) {
        if (i >= 0 && i < FRAMES.length) Pin.prefs(c).edit().putInt("frame", i).apply();
    }

    public static void setCardStyle(Context c, int i) {
        if (i >= 0 && i < CARD_STYLES.length) Pin.prefs(c).edit().putInt("cardstyle", i).apply();
    }

    /** بصمة الثيم الحالي لإعادة الرسم عند التغيير */
    public static int stamp(Context c) { return index(c) * 100 + frame(c) * 10 + cardStyle(c); }
}
