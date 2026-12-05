package com.apptv.m92;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** الأجهزة المسموح لها بالتحكم: كل جوال جديد يحتاج موافقة على التلفاز مرة واحدة. */
public final class Devices {
    private Devices() {}

    private static final Map<String, Long> lastPrompt = new HashMap<>();
    private static final Map<String, Long> deniedUntil = new HashMap<>();

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Devices", Context.MODE_PRIVATE); }

    public static boolean required(Context c) { return Pin.prefs(c).getBoolean("approve_devices", true); }

    public static boolean isApproved(Context c, String id) {
        return id != null && !id.isEmpty() && prefs(c).contains(id);
    }

    public static void approve(Context c, String id, String name) {
        prefs(c).edit().putString(id, name == null || name.isEmpty() ? "جهاز" : name).apply();
        synchronized (Devices.class) { deniedUntil.remove(id); }
    }

    public static void deny(String id) {
        synchronized (Devices.class) { deniedUntil.put(id, System.currentTimeMillis() + 10 * 60000L); }
    }

    public static void remove(Context c, String id) { prefs(c).edit().remove(id).apply(); }

    /** قائمة [id, name] */
    public static List<String[]> list(Context c) {
        List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) out.add(new String[]{e.getKey(), String.valueOf(e.getValue())});
        return out;
    }

    /** يعرض طلب الموافقة على التلفاز (مرة كل 20 ثانية لنفس الجهاز، ولا يُعاد بعد الرفض لـ 10 دقائق) */
    public static synchronized void request(Context launcher, String id, String name) {
        long now = System.currentTimeMillis();
        Long denied = deniedUntil.get(id);
        if (denied != null && denied > now) return;
        Long last = lastPrompt.get(id);
        if (last != null && now - last < 20000) return;
        lastPrompt.put(id, now);
        Intent i = new Intent(launcher, ApproveActivity.class).putExtra("id", id).putExtra("name", name);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { launcher.startActivity(i); } catch (Exception ignored) {}
    }
}
