package com.apptv.m92;

import android.content.Context;

/**
 * إعداد الخلفية المتحركة للشاشة الرئيسية. الأنماط اللونية خفيفة (توهج)، والأنماط الطبيعية
 * (سماء/بحر/أزهار) مرسومة إجرائياً بالكامل بـ Canvas بلا أي ملف فيديو أو صورة، فتبقى خفيفة الموارد.
 */
final class AnimBg {
    private AnimBg() {}
    static final int OFF = 0, DRIFT = 1, PULSE = 2, SKY = 3, SEA = 4, PETALS = 5;
    static final String[] NAMES = {"إيقاف", "انجراف ناعم", "نبض لطيف", "سماء وغيوم", "بحر وأمواج", "أزهار متساقطة"};

    static int mode(Context c) {
        int i = Pin.prefs(c).getInt("animbg", DRIFT);
        return i >= OFF && i <= PETALS ? i : DRIFT;
    }

    static void set(Context c, int m) { Pin.prefs(c).edit().putInt("animbg", m).apply(); }
}
