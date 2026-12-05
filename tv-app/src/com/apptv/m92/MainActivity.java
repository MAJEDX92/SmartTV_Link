package com.apptv.m92;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_MIRROR = 1001;
    private final Handler handler = new Handler();
    private boolean visible;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                toast("فعّل صلاحية الملفات للتطبيق من الإعدادات");
            }
        }
        if (!ServerService.running) startServer();

        findViewById(R.id.btnStartServer).setOnClickListener(v -> {
            if (ServerService.running) stopService(new Intent(this, ServerService.class));
            else startServer();
            handler.postDelayed(this::refresh, 400);
        });
        findViewById(R.id.btnEnableAccess).setOnClickListener(v -> {
            toast("اختر TV_M92 وفعّلها");
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        findViewById(R.id.btnOverlayPermission).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                toast("هذا الإعداد غير متاح في تلفازك، خدمة التحكم تكفي");
            }
        });
        findViewById(R.id.btnStartMirror).setOnClickListener(v -> {
            if (ScreenCaptureService.active) {
                stopService(new Intent(this, ScreenCaptureService.class));
                handler.postDelayed(this::refresh, 400);
            } else {
                MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                startActivityForResult(mgr.createScreenCaptureIntent(), REQ_MIRROR);
            }
        });
        findViewById(R.id.btnNewPin).setOnClickListener(v -> {
            Pin.regenerate(this);
            refresh();
            toast("تم إنشاء رمز جديد، أدخله في الجوال");
        });
        findViewById(R.id.btnAutoStart).setOnClickListener(v -> {
            boolean on = !Pin.prefs(this).getBoolean("autostart", true);
            Pin.prefs(this).edit().putBoolean("autostart", on).apply();
            refresh();
        });

        findViewById(R.id.btnStartServer).requestFocus();
    }

    private void startServer() {
        Intent si = new Intent(this, ServerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si); else startService(si);
    }

    @Override protected void onResume() { super.onResume(); visible = true; loop.run(); }
    @Override protected void onPause() { super.onPause(); visible = false; handler.removeCallbacks(loop); }

    private final Runnable loop = new Runnable() { public void run() {
        if (!visible) return;
        refresh();
        handler.postDelayed(this, 3000);
    }};

    private void refresh() {
        ((TextView) findViewById(R.id.ipText)).setText(getIp() + " : 8080");
        ((TextView) findViewById(R.id.pinText)).setText(Pin.get(this));
        chip(R.id.chipServer, ServerService.running, "الخادم يعمل", "الخادم متوقف");
        chip(R.id.chipAccess, TvAccessibilityService.instance != null, "التحكم مفعّل", "التحكم غير مفعّل");
        chip(R.id.chipMirror, ScreenCaptureService.active, "البث يعمل", "البث متوقف");
        ((TextView) findViewById(R.id.serverLabel)).setText(ServerService.running ? "إيقاف الخادم" : "تشغيل الخادم");
        ((TextView) findViewById(R.id.mirrorLabel)).setText(ScreenCaptureService.active ? "إيقاف البث" : "بث الشاشة");
        ((TextView) findViewById(R.id.autoLabel)).setText(Pin.prefs(this).getBoolean("autostart", true) ? "تشغيل تلقائي: نعم" : "تشغيل تلقائي: لا");
        loadRecentFiles();
    }

    private void chip(int id, boolean on, String onText, String offText) {
        TextView t = findViewById(id);
        t.setText((on ? "● " : "○ ") + (on ? onText : offText));
        t.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip_off);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_MIRROR && res == RESULT_OK && data != null) {
            Intent si = new Intent(this, ScreenCaptureService.class);
            si.putExtra("data", data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si); else startService(si);
            toast("بدأ بث الشاشة");
            handler.postDelayed(this::refresh, 800);
        }
    }

    /** أحدث 25 ملفاً من كل مجلدات TV_Inbox */
    private void loadRecentFiles() {
        LinearLayout c = findViewById(R.id.recentFilesContainer);
        c.removeAllViews();
        List<File> all = new ArrayList<>();
        collect(new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox"), all, 0);
        Collections.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = 0; i < Math.min(25, all.size()); i++) {
            File f = all.get(i);
            TextView tv = new TextView(this);
            tv.setText(icon(f.getName()) + "  " + f.getName() + "   ·   " + f.getParentFile().getName());
            tv.setTextColor(0xFFF8FAFC);
            tv.setTextSize(14f);
            tv.setSingleLine(true);
            tv.setPadding(4, 10, 4, 10);
            c.addView(tv);
        }
        if (all.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("لا توجد ملفات بعد. أرسل ملفاً من الجوال وسيظهر هنا.");
            tv.setTextColor(0xFF94A3B8);
            tv.setTextSize(14f);
            c.addView(tv);
        }
    }

    private static void collect(File dir, List<File> out, int depth) {
        File[] files = dir.listFiles();
        if (files == null || depth > 2) return;
        for (File f : files) { if (f.isDirectory()) collect(f, out, depth + 1); else out.add(f); }
    }

    private static String icon(String name) {
        String n = name.toLowerCase();
        if (n.matches(".*\\.(jpg|jpeg|png|gif|webp|heic|bmp)$")) return "🖼";
        if (n.matches(".*\\.(mp4|mkv|mov|avi|webm|3gp)$")) return "🎬";
        if (n.matches(".*\\.(mp3|m4a|aac|wav|ogg|flac)$")) return "🎵";
        if (n.endsWith(".apk")) return "📦";
        return "📄";
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private static String getIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    String n = ni.getName();
                    if (n.startsWith("wlan") || n.startsWith("eth")) return a.getHostAddress();
                    if (fallback == null) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return fallback != null ? fallback : "غير متصل بالشبكة";
    }
}
