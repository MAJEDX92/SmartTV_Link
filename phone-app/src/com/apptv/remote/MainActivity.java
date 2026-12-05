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
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private SharedPreferences prefs;
    private View statusDot;
    private TextView statusText;
    private final Handler handler = new Handler();
    private boolean visible;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = Net.prefs(this);
        statusDot = findViewById(R.id.statusDot);
        statusText = findViewById(R.id.statusText);

        View.OnClickListener settings = v -> startActivity(new Intent(this, SettingsActivity.class));
        findViewById(R.id.btnSettings).setOnClickListener(settings);
        findViewById(R.id.statusPill).setOnClickListener(settings);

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

        findViewById(R.id.btnSleep).setOnClickListener(v -> {
            if (!connected()) return;
            new AlertDialog.Builder(this).setMessage("إطفاء شاشة التلفاز؟")
                .setPositiveButton("إطفاء", (d, w) -> Net.get(this, Net.base(this) + "key?v=SLEEP", null))
                .setNegativeButton("إلغاء", null).show();
        });

        findViewById(R.id.btnLink).setOnClickListener(v -> { if (connected()) askLink(); });

        findViewById(R.id.sendFileBtn).setOnClickListener(v -> {
            if (!connected()) return;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(Intent.createChooser(i, "اختر ملفاً"), PICK_FILE);
        });

        // أول تشغيل: ابحث عن التلفاز تلقائياً
        if (Net.ip(this).isEmpty()) handler.postDelayed(() -> Discovery.scan(this, (ip, name) -> setStatus(name)), 600);
    }

    private void askLink() {
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        in.setHint("youtube.com/...");
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = cm != null ? cm.getPrimaryClip() : null;
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            if (cs != null && cs.toString().matches("(?s).*(https?://|www\\.).*")) in.setText(cs.toString().trim());
        }
        new AlertDialog.Builder(this).setTitle("فتح رابط على التلفاز").setView(in)
            .setPositiveButton("فتح", (d, w) -> {
                String url = in.getText().toString().trim();
                if (url.isEmpty()) return;
                if (!url.contains("://")) url = "https://" + url;
                Net.get(this, Net.base(this) + "open?url=" + Net.q(url), body -> Net.toast(this, "تم فتح الرابط على التلفاز"));
            })
            .setNegativeButton("إلغاء", null).show();
    }

    // ---------- حالة الاتصال ----------
    @Override protected void onResume() { super.onResume(); visible = true; statusLoop.run(); }
    @Override protected void onPause() { super.onPause(); visible = false; handler.removeCallbacks(statusLoop); }

    private final Runnable statusLoop = new Runnable() { public void run() {
        if (!visible) return;
        final String ip = Net.ip(MainActivity.this);
        if (ip.isEmpty()) setStatus(null);
        else new Thread(() -> { final String name = Net.ping(ip, 1200); runOnUiThread(() -> setStatus(name)); }).start();
        handler.postDelayed(this, 5000);
    }};

    private void setStatus(String name) {
        statusDot.setBackgroundResource(name != null ? R.drawable.dot_on : R.drawable.dot_off);
        statusText.setText(name != null ? name : Net.ip(this).isEmpty() ? "اضغط للاتصال" : "غير متصل");
    }

    // ---------- الحافظة: أندرويد 10+ يسمح بقراءتها فقط والتطبيق في الواجهة ----------
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && prefs.getBoolean("clip_save", true)) saveClipboard();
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
                && prefs.getBoolean("vol_keys", true) && !Net.ip(this).isEmpty()) {
            Net.send(this, Net.base(this) + "volume?v=" + (keyCode == KeyEvent.KEYCODE_VOLUME_UP ? "up" : "down"));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---------- مساعدات ----------
    private boolean connected() {
        if (!Net.ip(this).isEmpty()) return true;
        Net.toast(this, "اتصل بالتلفاز أولاً من الإعدادات");
        startActivity(new Intent(this, SettingsActivity.class));
        return false;
    }

    private void bind(int id, final String type, final String val) {
        findViewById(id).setOnClickListener(v -> {
            Ui.haptic(v);
            if (connected()) Net.get(this, Net.base(this) + type + "?v=" + Net.q(val), null);
        });
    }

    private void open(int id, final Class<?> cls) {
        findViewById(id).setOnClickListener(v -> { if (connected()) startActivity(new Intent(this, cls)); });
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
