package com.apptv.m92;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;

/** رمز الاقتران: 4 أرقام تظهر على التلفاز، والجوال يرسلها مع كل طلب. */
public final class Pin {
    private Pin() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Settings", Context.MODE_PRIVATE); }

    public static String get(Context c) {
        String p = prefs(c).getString("pin", null);
        return p != null ? p : regenerate(c);
    }

    public static String regenerate(Context c) {
        String p = String.format(java.util.Locale.US, "%04d", new SecureRandom().nextInt(10000));
        prefs(c).edit().putString("pin", p).apply();
        return p;
    }

    public static boolean check(Context c, String given) {
        return given != null && given.trim().equals(get(c));
    }
}
