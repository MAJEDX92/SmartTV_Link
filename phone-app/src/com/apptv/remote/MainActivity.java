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

public class MainActivity extends BaseActivity {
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
        open(R.id.btnAppsStrip, AppsActivity.class);
        findViewById(R.id.btnPower).setOnClickListener(v -> {
            if (!connected()) return;
            new AlertDialog.Builder(this).setMessage("إطفاء شاشة التلفاز؟")
                .setPositiveButton("إطفاء", (d, w) -> Net.get(this, Net.base(this) + "key?v=SLEEP", null))
                .setNegativeButton("إلغاء", null).show();
        });
        open(R.id.btnFiles, FileBrowserActivity.class);
        open(R.id.btnScreen, ScreenViewActivity.class);
        findViewById(R.id.btnClipboard).setOnClickListener(v -> startActivity(new Intent(this, ClipboardActivity.class)));

        findViewById(R.id.btnSleep).setOnClickListener(v -> {
            if (!connected()) return;
            new AlertDialog.Builder(this).setMessage("إطفاء شاشة التلفاز؟")
                .setPositiveButton("إطفاء", (d, w) -> Net.get(this, Net.base(this) + "key?v=SLEEP", null))
                .setNegativeButton("إلغاء", null).show();
        });

        findViewById(R.id.btnOpenTvApp).setOnClickListener(v -> {
            if (connected()) Net.get(this, Net.base(this) + "home", body -> Net.toast(this, "تم فتح TV M92 على التلفاز"));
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

        findViewById(R.id.btnCast).setOnClickListener(v -> { if (connected()) startActivity(new Intent(this, ProjectActivity.class)); });
        findViewById(R.id.btnYoutube).setOnClickListener(v -> { if (connected()) askYoutube(); });
        findViewById(R.id.btnTimer).setOnClickListener(v -> { if (connected()) askTimer(); });
        findViewById(R.id.updateBar).setOnClickListener(v -> {
            Updater.Info i = Updater.cached(this);
            if (i != null) Updater.prompt(this, i);
        });

        // إشعارات التحديث تحتاج إذناً في أندرويد 13+
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
        Updater.check(this, (newer, err) -> {
            showUpdate();
            if (newer != null) {
                if (getIntent().getBooleanExtra("update", false)) Updater.prompt(this, newer);
                else Updater.notifyAvailable(this, newer);
            }
        });

        // أول تشغيل: ابحث عن التلفاز تلقائياً
        if (!Net.configured(this)) handler.postDelayed(() -> Discovery.scan(this, (ip, name) -> setStatus(name)), 600);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("update", false)) {
            Updater.Info i = Updater.cached(this);
            if (i != null) Updater.prompt(this, i);
        }
    }

    private void showUpdate() {
        Updater.Info i = Updater.cached(this);
        findViewById(R.id.updateBar).setVisibility(i != null ? View.VISIBLE : View.GONE);
        if (i != null) ((TextView) findViewById(R.id.updateText)).setText("تحديث جديد متوفر · " + i.name);
    }

    private void askYoutube() {
        final EditText in = new EditText(this);
        in.setHint("ماذا تريد أن تشاهد؟");
        in.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("بحث يوتيوب على التلفاز").setView(in)
            .setPositiveButton("بحث", (d, w) -> Net.youtube(this, in.getText().toString()))
            .setNeutralButton("بالصوت", (d, w) -> startVoice())
            .setNegativeButton("إلغاء", null).show();
    }

    private static final int VOICE = 9;
    private void startVoice() {
        try {
            Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-SA");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "قل ما تريد البحث عنه");
            startActivityForResult(i, VOICE);
        } catch (Exception e) { Net.toast(this, "البحث الصوتي غير متاح في جوالك"); }
    }

    private void askTimer() {
        final int[] mins = {15, 30, 45, 60, 90, 120, 0};
        String[] names = {"15 دقيقة", "30 دقيقة", "45 دقيقة", "ساعة", "ساعة ونصف", "ساعتان", "إلغاء المؤقت"};
        new AlertDialog.Builder(this).setTitle("إطفاء شاشة التلفاز بعد")
            .setItems(names, (d, w) -> Net.get(this, Net.base(this) + "timer?min=" + mins[w], body ->
                Net.toast(this, mins[w] == 0 ? "تم إلغاء المؤقت" : "ستنطفئ الشاشة بعد " + names[w])))
            .show();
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
    @Override protected void onResume() { super.onResume(); visible = true; statusLoop.run(); showUpdate(); }
    @Override protected void onPause() { super.onPause(); visible = false; handler.removeCallbacks(statusLoop); }

    private long lastAutoScan;

    private final Runnable statusLoop = new Runnable() { public void run() {
        if (!visible) return;
        if (!Net.configured(MainActivity.this)) setStatus(null);
        else new Thread(() -> {
            final String[] r = Net.resolve(MainActivity.this);
            runOnUiThread(() -> {
                setStatus(r == null ? null : r[1]
                    + (Net.viaRelay(MainActivity.this) ? " · عبر الإنترنت" : Net.isRemote(MainActivity.this) ? " · خارج المنزل" : ""));
                // فشل العنوان المحفوظ داخل المنزل: غالباً تغيّر IP التلفاز → إعادة مسح واتصال تلقائي صامت
                if (r == null && !Net.isRemote(MainActivity.this) && !Net.viaRelay(MainActivity.this)
                        && System.currentTimeMillis() - lastAutoScan > 15000) {
                    lastAutoScan = System.currentTimeMillis();
                    Discovery.autoReconnect(MainActivity.this, (ip, name) -> setStatus(name));
                }
            });
        }).start();
        handler.postDelayed(this, 5000);
    }};

    private void setStatus(String name) {
        statusDot.setBackgroundResource(name != null ? R.drawable.dot_on : R.drawable.dot_off);
        statusText.setText(name != null ? name : !Net.configured(this) ? "اضغط للاتصال" : "غير متصل");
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
                && prefs.getBoolean("vol_keys", true) && Net.configured(this)) {
            Net.send(this, Net.base(this) + "volume?v=" + (keyCode == KeyEvent.KEYCODE_VOLUME_UP ? "up" : "down"));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---------- مساعدات ----------
    private boolean connected() {
        if (Net.configured(this)) return true;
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
        if (req == VOICE && res == RESULT_OK && data != null) {
            java.util.ArrayList<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) Net.youtube(this, r.get(0));
            return;
        }
        if (req != PICK_FILE || res != RESULT_OK || data == null) return;
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) Uploader.upload(this, data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) {
            Uploader.upload(this, data.getData());
        }
    }
}
