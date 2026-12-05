package com.apptv.remote;

import android.content.Context;

/** الثيمات المتاحة (تُختار من الإعدادات). */
public final class Themes {
    private Themes() {}

    public static final int[] IDS = {
        R.style.AppTheme_Aurora, R.style.AppTheme_Neon, R.style.AppTheme_Sunset,
        R.style.AppTheme_Ocean, R.style.AppTheme_Royal, R.style.AppTheme_Carbon
    };
    public static final String[] NAMES = {"شفق قطبي", "نيون", "غروب", "محيط", "ملكي", "كربون"};

    public static int index(Context c) {
        int i = Net.prefs(c).getInt("theme", 0);
        return i >= 0 && i < IDS.length ? i : 0;
    }

    public static int res(Context c) { return IDS[index(c)]; }

    public static void set(Context c, int i) {
        if (i >= 0 && i < IDS.length) Net.prefs(c).edit().putInt("theme", i).apply();
    }
}
