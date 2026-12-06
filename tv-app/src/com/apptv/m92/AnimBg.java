package com.apptv.m92;

import android.content.Context;

/** إعداد الخلفية المتحركة للشاشة الرئيسية: إيقاف، انجراف ناعم، أو نبض لطيف. يُختار من الإعدادات. */
final class AnimBg {
    private AnimBg() {}
    static final int OFF = 0, DRIFT = 1, PULSE = 2;
    static final String[] NAMES = {"إيقاف", "انجراف ناعم", "نبض لطيف"};

    static int mode(Context c) {
        int i = Pin.prefs(c).getInt("animbg", DRIFT);
        return i >= OFF && i <= PULSE ? i : DRIFT;
    }

    static void set(Context c, int m) { Pin.prefs(c).edit().putInt("animbg", m).apply(); }
}
