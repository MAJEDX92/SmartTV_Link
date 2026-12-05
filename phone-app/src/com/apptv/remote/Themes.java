package com.apptv.remote;

import android.content.Context;

/** الثيمات المتاحة (تُختار من الإعدادات). */
public final class Themes {
    private Themes() {}

    public static final int[] IDS = {
        R.style.AppTheme_Graphite, R.style.AppTheme_Black, R.style.AppTheme_Midnight,
        R.style.AppTheme_Gold, R.style.AppTheme_Emerald, R.style.AppTheme_Wine
    };
    public static final String[] NAMES = {"رمادي فخم", "أسود زجاجي", "أزرق ليلي", "ذهبي ملكي", "زمردي", "عنابي"};

    public static int index(Context c) {
        int i = Net.prefs(c).getInt("theme", 0);
        return i >= 0 && i < IDS.length ? i : 0;
    }

    public static int res(Context c) { return IDS[index(c)]; }

    public static void set(Context c, int i) {
        if (i >= 0 && i < IDS.length) Net.prefs(c).edit().putInt("theme", i).apply();
    }
}
