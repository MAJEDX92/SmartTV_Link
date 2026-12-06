package com.apptv.m92;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public class MainActivity extends BaseActivity {
    private final Handler handler = new Handler();
    private boolean visible;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                Toast.makeText(this, "فعّل صلاحية الملفات من الإعدادات", Toast.LENGTH_LONG).show();
            }
        }
        if (!ServerService.running) startServer(this);
        requestIgnoreBatteryOptimizations();

        findViewById(R.id.btnSettings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.libReceived).setOnClickListener(v ->
            startActivity(new Intent(this, LibraryActivity.class).putExtra("mode", LibraryActivity.RECEIVED)));
        UiFx.focusScale(findViewById(R.id.libReceived));
        lib(R.id.libVideos, Media.VIDEOS);
        lib(R.id.libPictures, Media.PICTURES);
        lib(R.id.libMusic, Media.MUSIC);
        lib(R.id.libDocuments, Media.DOCUMENTS);
        lib(R.id.libApps, Media.APPS);
        findViewById(R.id.btnUpdate).setOnClickListener(v -> {
            Updater.Info i = Updater.cached(this);
            if (i != null) Updater.prompt(this, i);
        });
        findViewById(R.id.libVideos).requestFocus();

        Updater.check(this, (newer, err) -> {
            refresh();
            if (newer != null && getIntent().getBooleanExtra("update", false)) Updater.prompt(this, newer);
        });
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("update", false)) {
            Updater.Info i = Updater.cached(this);
            if (i != null) Updater.prompt(this, i);
        }
    }

    private void lib(int id, final String cat) {
        View v = findViewById(id);
        v.setOnClickListener(x -> startActivity(new Intent(this, LibraryActivity.class).putExtra("mode", cat)));
        UiFx.focusScale(v);
    }

    /**
     * بعض أنظمة تشغيل أجهزة التلفاز تطفئ الخدمات الأمامية بعد فترة لتوفير الطاقة، فيتوقف الخادم
     * وخدمة التحكم دون سبب واضح للمستخدم. استثناء التطبيق من إدارة البطارية يمنع ذلك.
     */
    private void requestIgnoreBatteryOptimizations() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
            }
        } catch (Exception ignored) {}
    }

    static void startServer(android.content.Context c) {
        Intent si = new Intent(c, ServerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(si); else c.startService(si);
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        loop.run();
        ((AnimatedBg) findViewById(R.id.animBg)).start();
    }

    @Override protected void onPause() {
        super.onPause();
        visible = false;
        handler.removeCallbacks(loop);
        ((AnimatedBg) findViewById(R.id.animBg)).stop();
    }

    private final Runnable loop = new Runnable() { public void run() {
        if (!visible) return;
        refresh();
        handler.postDelayed(this, 3000);
    }};

    private void refresh() {
        chip(R.id.chipServer, ServerService.running, "الخادم يعمل", "الخادم متوقف");
        chip(R.id.chipAccess, TvAccessibilityService.instance != null, "التحكم مفعّل", "التحكم غير مفعّل");
        chip(R.id.chipMirror, ScreenCaptureService.active || TvAccessibilityService.canCapture(), "البث جاهز", "البث غير جاهز");

        Updater.Info upd = Updater.cached(this);
        findViewById(R.id.btnUpdate).setVisibility(upd != null ? View.VISIBLE : View.GONE);
        if (upd != null) ((TextView) findViewById(R.id.updateText)).setText("تحديث " + upd.name);

        count(R.id.countVideos, Media.VIDEOS);
        count(R.id.countPictures, Media.PICTURES);
        count(R.id.countMusic, Media.MUSIC);
        count(R.id.countDocuments, Media.DOCUMENTS);
        count(R.id.countApps, Media.APPS);

        int unseen = Media.unseen(this);
        int received = Media.received(this).size();
        ((TextView) findViewById(R.id.countReceived)).setText(
            unseen > 0 ? (unseen > 99 ? "99+" : unseen) + " جديد" : (received == 0 ? "فارغ" : received + " ملف"));
    }

    private void count(int id, String cat) {
        if (Media.APPS.equals(cat) && !"idle".equals(AppInstaller.lastStatus) && !"done".equals(AppInstaller.lastStatus)) {
            String s = "installing".equals(AppInstaller.lastStatus) ? "جارٍ تثبيت " + AppInstaller.lastName : "فشل تثبيت " + AppInstaller.lastName;
            ((TextView) findViewById(id)).setText(s);
            return;
        }
        int n = Media.list(cat).size();
        ((TextView) findViewById(id)).setText(n == 0 ? "فارغ" : n + " ملف");
    }

    private void chip(int id, boolean on, String onText, String offText) {
        TextView t = findViewById(id);
        t.setText((on ? "● " : "○ ") + (on ? onText : offText));
        t.setAlpha(on ? 1f : 0.7f);
        t.setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip_off);
    }

    /** عنوان Tailscale (100.64.0.0/10) للوصول من خارج المنزل، أو null */
    static String getTailscaleIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    byte[] b = a.getAddress();
                    if ((b[0] & 0xFF) == 100 && (b[1] & 0xFF) >= 64 && (b[1] & 0xFF) <= 127) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    static String getIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    String n = ni.getName();
                    if (n.startsWith("wlan") || n.startsWith("eth")) return a.getHostAddress();
                    if (fallback == null && a.isSiteLocalAddress()) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return fallback != null ? fallback : "غير متصل بالشبكة";
    }
}
