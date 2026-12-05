package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private EditText ipInput, urlInput;
    private SharedPreferences prefs;
    private View statusDot;
    private TextView statusText;
    private final Handler handler = new Handler();
    private boolean visible, scanning;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = Net.prefs(this);
        ipInput = findViewById(R.id.ipInput);
        urlInput = findViewById(R.id.urlInput);
        statusDot = findViewById(R.id.statusDot);
        statusText = findViewById(R.id.statusText);
        ipInput.setText(prefs.getString("tv_ip", ""));

        findViewById(R.id.btnSaveIp).setOnClickListener(v -> {
            prefs.edit().putString("tv_ip", ipInput.getText().toString().trim()).apply();
            Net.toast(this, "تم حفظ الـ IP");
            checkStatus();
        });
        findViewById(R.id.btnScan).setOnClickListener(v -> scan());

        bind(R.id.btnUp, "key", "UP"); bind(R.id.btnDown, "key", "DOWN");
        bind(R.id.btnLeft, "key", "LEFT"); bind(R.id.btnRight, "key", "RIGHT");
        bind(R.id.btnOk, "key", "OK"); bind(R.id.btnBack, "key", "BACK");
        bind(R.id.btnHome, "key", "HOME"); bind(R.id.btnRecent, "key", "RECENT");
        bind(R.id.btnVolUp, "volume", "up"); bind(R.id.btnVolDown, "volume", "down");
        bind(R.id.btnMute, "volume", "mute");
        bind(R.id.btnPrev, "media", "prev"); bind(R.id.btnPlayPause, "media", "playpause");
        bind(R.id.btnNext, "media", "next");

        open(R.id.btnMouse, TouchpadActivity.class);
        open(R.id.btnType, TypeActivity.class);
        open(R.id.btnApps, AppsActivity.class);
        open(R.id.btnFiles, FileBrowserActivity.class);
        open(R.id.btnScreen, ScreenViewActivity.class);
        findViewById(R.id.btnClipboard).setOnClickListener(v -> startActivity(new Intent(this, ClipboardActivity.class)));
        findViewById(R.id.btnSettings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        findViewById(R.id.btnSleep).setOnClickListener(v -> {
            if (ip() == null) return;
            new AlertDialog.Builder(this).setMessage("إطفاء شاشة التلفاز؟")
                .setPositiveButton("إطفاء", (d, w) -> Net.get(this, Net.base(this) + "key?v=SLEEP", null))
                .setNegativeButton("إلغاء", null).show();
        });

        findViewById(R.id.sendUrlBtn).setOnClickListener(v -> {
            String url = urlInput.getText().toString().trim();
            if (ip() == null) return;
            if (url.isEmpty()) { Net.toast(this, "أدخل الرابط"); return; }
            if (!url.contains("://")) url = "https://" + url;
            Net.get(this, Net.base(this) + "open?url=" + Net.q(url), body -> Net.toast(this, "تم فتح الرابط على التلفاز"));
        });

        findViewById(R.id.sendFileBtn).setOnClickListener(v -> {
            if (ip() == null) return;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(Intent.createChooser(i, "اختر ملفاً"), PICK_FILE);
        });

        if (prefs.getString("tv_ip", "").isEmpty()) handler.postDelayed(this::scan, 600);
    }

    // ---------- حالة الاتصال ----------
    @Override protected void onResume() { super.onResume(); visible = true; statusLoop.run(); }
    @Override protected void onPause() { super.onPause(); visible = false; handler.removeCallbacks(statusLoop); }

    private final Runnable statusLoop = new Runnable() { public void run() {
        if (!visible) return;
        checkStatus();
        handler.postDelayed(this, 5000);
    }};

    private void checkStatus() {
        final String ip = ipInput.getText().toString().trim();
        if (ip.isEmpty()) { setStatus(null); return; }
        new Thread(() -> {
            final String name = Net.ping(ip, 1200);
            runOnUiThread(() -> setStatus(name));
        }).start();
    }

    private void setStatus(String name) {
        statusDot.setBackgroundResource(name != null ? R.drawable.dot_on : R.drawable.dot_off);
        statusText.setText(name != null ? "متصل · " + name : "غير متصل");
    }

    // ---------- البحث التلقائي عن التلفاز ----------
    private void scan() {
        if (scanning) return;
        final String self = localIp();
        if (self == null) { Net.toast(this, "اتصل بشبكة Wi-Fi أولاً"); return; }
        scanning = true;
        Net.toast(this, "جاري البحث عن التلفاز في الشبكة...");
        final String prefix = self.substring(0, self.lastIndexOf('.') + 1);
        new Thread(() -> {
            final List<String[]> found = Collections.synchronizedList(new ArrayList<>());
            ExecutorService ex = Executors.newFixedThreadPool(48);
            for (int i = 1; i < 255; i++) {
                final String ip = prefix + i;
                if (ip.equals(self)) continue;
                ex.submit(() -> {
                    String name = Net.ping(ip, 700);
                    if (name != null) found.add(new String[]{ip, name});
                });
            }
            ex.shutdown();
            try { ex.awaitTermination(25, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            runOnUiThread(() -> { scanning = false; showScan(found); });
        }).start();
    }

    private void showScan(final List<String[]> found) {
        if (isFinishing()) return;
        if (found.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("لم يتم العثور على التلفاز")
                .setMessage("تأكد أن تطبيق TV M92 مفتوح على التلفاز وأن الجهازين على نفس شبكة Wi-Fi.")
                .setPositiveButton("حسناً", null).show();
            return;
        }
        if (found.size() == 1) { choose(found.get(0)); return; }
        String[] names = new String[found.size()];
        for (int i = 0; i < names.length; i++) names[i] = found.get(i)[1] + "  (" + found.get(i)[0] + ")";
        new AlertDialog.Builder(this).setTitle("اختر التلفاز").setItems(names, (d, w) -> choose(found.get(w))).show();
    }

    private void choose(String[] tv) {
        ipInput.setText(tv[0]);
        prefs.edit().putString("tv_ip", tv[0]).apply();
        Net.toast(this, "تم الاتصال بـ " + tv[1]);
        setStatus(tv[1]);
    }

    private static String localIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    if (ni.getName().startsWith("wlan")) return a.getHostAddress();
                    if (fallback == null && a.isSiteLocalAddress()) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }

    // ---------- الحافظة: أندرويد 10+ يسمح بقراءتها فقط والتطبيق في الواجهة ----------
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) saveClipboard();
    }

    private void saveClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return;
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            if (cs == null) return;
            String text = cs.toString().trim();
            if (text.isEmpty() || text.equals(prefs.getString("last_clip", ""))) return;
            long t = System.currentTimeMillis();
            prefs.edit().putString("last_clip", text).putString("clip_" + t, text).putLong("clip_" + t + "_time", t).apply();
        } catch (Exception ignored) {}
    }

    // ---------- أزرار الصوت في الجوال تتحكم بالتلفاز ----------
    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                && prefs.getBoolean("vol_keys", true) && !prefs.getString("tv_ip", "").isEmpty()) {
            Net.send(this, Net.base(this) + "volume?v=" + (keyCode == KeyEvent.KEYCODE_VOLUME_UP ? "up" : "down"));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---------- مساعدات ----------
    private String ip() {
        String ip = ipInput.getText().toString().trim();
        if (ip.isEmpty()) { Net.toast(this, "أدخل IP التلفاز أو اضغط 🔍 للبحث"); return null; }
        if (!ip.equals(prefs.getString("tv_ip", ""))) prefs.edit().putString("tv_ip", ip).apply();
        return ip;
    }

    private void bind(int id, final String type, final String val) {
        findViewById(id).setOnClickListener(v -> {
            Ui.haptic(v);
            if (ip() != null) Net.get(this, Net.base(this) + type + "?v=" + Net.q(val), null);
        });
    }

    private void open(int id, final Class<?> cls) {
        findViewById(id).setOnClickListener(v -> { if (ip() != null) startActivity(new Intent(this, cls)); });
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK_FILE || res != RESULT_OK || data == null) return;
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) Uploader.upload(this, data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            Uploader.upload(this, data.getData());
        }
    }
}
