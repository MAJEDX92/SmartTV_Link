package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Map;

/** كل ما يخص الريموت: الاتصال، التحكم، الحافظة. */
public class SettingsActivity extends BaseActivity {
    private static final int[] DAYS = {1, 2, 7, 30};
    private static final int REQ_BACKGROUND = 91;
    private SharedPreferences prefs;
    private EditText ipInput;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        Ui.header(this, "الإعدادات", "Remote M92 · الإصدار " + Updater.currentName(this));
        prefs = Net.prefs(this);

        ipInput = findViewById(R.id.ipInput);
        ipInput.setText(Net.ip(this));
        final EditText remoteInput = findViewById(R.id.remoteInput);
        remoteInput.setText(Net.remote(this));
        findViewById(R.id.btnSaveIp).setOnClickListener(v -> {
            prefs.edit().putString("tv_ip", ipInput.getText().toString().trim()).remove("active_ip").apply();
            hello();
        });
        findViewById(R.id.btnSaveRemote).setOnClickListener(v -> {
            prefs.edit().putString("tv_remote", remoteInput.getText().toString().trim()).apply();
            Net.toast(this, "تم الحفظ · يُستخدم تلقائياً عندما تكون خارج المنزل");
        });
        findViewById(R.id.btnScan).setOnClickListener(v -> Discovery.scan(this, (ip, name) -> { ipInput.setText(ip); hello(); }));
        findViewById(R.id.rowPin).setOnClickListener(v -> Net.askPin(this));
        findViewById(R.id.rowShowPin).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            Net.get(this, Net.base(this) + "pin", pin -> new AlertDialog.Builder(this)
                .setTitle("رمز الاقتران الحالي").setMessage(pin.trim())
                .setPositiveButton("حسناً", null).show());
        });

        // عبر الإنترنت: الربط يتم مرة واحدة من داخل المنزل
        final EditText relayInput = findViewById(R.id.relayInput);
        relayInput.setText(Relay.url(this));
        showRelay();
        findViewById(R.id.btnRelayLink).setOnClickListener(v -> {
            final String url = relayInput.getText().toString().trim();
            if (url.isEmpty()) { Net.toast(this, "الصق رابط قاعدة بيانات Firebase أولاً"); return; }
            if (Net.ip(this).isEmpty()) { Net.toast(this, "احفظ عنوان التلفاز في المنزل أولاً"); return; }
            Net.toast(this, "جاري الربط...");
            new Thread(() -> {
                java.net.HttpURLConnection c = null;
                try {
                    c = Net.open(this, "http://" + Net.ip(this) + ":8080/relay/setup?url=" + Net.q(url));
                    int code = c.getResponseCode();
                    if (code == 401) { Net.askPin(this); return; }
                    if (code == 403) { Net.approval(this); return; }
                    String body = Net.readAll(c.getInputStream()).trim();
                    Relay.save(this, url, body);
                    Net.toast(this, "تم الربط ✓ تستطيع الآن التحكم من أي مكان");
                } catch (Exception e) {
                    Net.toast(this, "تعذر الربط · تأكد أنك في المنزل ومتصل بنفس شبكة التلفاز");
                } finally {
                    if (c != null) c.disconnect();
                    runOnUiThread(this::showRelay);
                }
            }).start();
        });
        findViewById(R.id.btnRelayOff).setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("إلغاء الاتصال عبر الإنترنت؟")
            .setPositiveButton("إلغاء الربط", (d, w) -> {
                if (!Net.ip(this).isEmpty()) Net.send(this, "http://" + Net.ip(this) + ":8080/relay/off");
                Relay.clear(this);
                prefs.edit().remove("active_ip").apply();
                showRelay();
            }).setNegativeButton("رجوع", null).show());

        toggle(R.id.swVolKeys, "vol_keys", true);
        toggle(R.id.swVibrate, "vibrate", true);
        toggle(R.id.swLive, "live_type", false);
        toggle(R.id.swAutoScreen, "screen_on", true);
        toggle(R.id.swClip, "clip_save", true);
        // البث عالي السلاسة الدائم: الحالة واللمستمع يُضبطان في loadMirrorStatus() عند الاتصال

        findViewById(R.id.btnClipDays).setOnClickListener(v -> {
            String[] names = new String[DAYS.length];
            for (int i = 0; i < DAYS.length; i++) names[i] = daysLabel(DAYS[i]);
            new AlertDialog.Builder(this).setTitle("مدة حفظ النصوص").setItems(names, (d, w) -> {
                prefs.edit().putInt("clip_days", DAYS[w]).apply();
                showDays();
            }).show();
        });
        findViewById(R.id.btnClipClear).setOnClickListener(v ->
            new AlertDialog.Builder(this).setMessage("مسح كل النصوص غير المثبّتة؟")
                .setPositiveButton("مسح", (d, w) -> clearClips()).setNegativeButton("إلغاء", null).show());
        showDays();

        // المظهر
        ((android.widget.FrameLayout) findViewById(R.id.themeHolder)).addView(ThemePicker.build(this, (t, f) -> {
            if (Net.configured(this)) Net.send(this, Net.base(this) + "theme?v=" + t + "&f=" + f); // نفس الثيم على التلفاز
            recreate();
        }));

        // التحديثات
        ((TextView) findViewById(R.id.versionText)).setText("الإصدار الحالي: " + Updater.currentName(this));
        findViewById(R.id.btnCheckUpdate).setOnClickListener(v -> {
            Net.toast(this, "جاري البحث...");
            Updater.check(this, (newer, err) -> {
                if (newer != null) Updater.prompt(this, newer);
                else Net.toast(this, err != null ? err : "لديك أحدث إصدار ✓");
            });
        });
        findViewById(R.id.btnBackgroundPick).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
            startActivityForResult(Intent.createChooser(i, "اختر صورة"), REQ_BACKGROUND);
        });
        findViewById(R.id.btnBackgroundClear).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            Net.get(this, Net.base(this) + "background/clear", body -> Net.toast(this, "تمت إزالة الخلفية"));
        });
        findViewById(R.id.btnServerRestart).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            Net.get(this, Net.base(this) + "server/restart", body -> Net.toast(this, "تمت إعادة تشغيل الخادم"));
        });
        findViewById(R.id.btnDeleteAllFiles).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            new AlertDialog.Builder(this).setMessage("حذف كل الملفات (فيديو وصور وموسيقى ومستندات) من التلفاز نهائياً؟")
                .setPositiveButton("حذف", (d, w) -> Net.get(this, Net.base(this) + "deleteall", body ->
                    Net.toast(this, "OK".equals(body.trim()) ? "تم حذف كل الملفات" : "تعذر الحذف")))
                .setNegativeButton("إلغاء", null).show();
        });
        findViewById(R.id.btnCleanNow).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            Net.toast(this, "جاري التنظيف...");
            Net.get(this, Net.base(this) + "cache/clean", body -> {
                ((TextView) findViewById(R.id.cleanStatusText)).setText(body.trim().isEmpty() ? "تم التنظيف" : body.trim());
                Net.toast(this, "تم التنظيف");
            });
        });
        findViewById(R.id.btnUpdateTv).setOnClickListener(v -> {
            if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
            Net.get(this, Net.base(this) + "update", body -> new AlertDialog.Builder(this)
                .setMessage("بدأ التلفاز بالبحث عن التحديث. إن وُجد ستظهر نافذة التثبيت على شاشة التلفاز، اضغط «تحديث» بالريموت.")
                .setPositiveButton("حسناً", null).show());
        });
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            String pin = Net.pin(this);
            ((TextView) findViewById(R.id.pinText)).setText(pin.isEmpty() ? "غير مُدخل" : "••" + pin.substring(Math.max(0, pin.length() - 2)));
        }
    }

    private void showRelay() {
        ((TextView) findViewById(R.id.relayStatus)).setText(Relay.configured(this)
            ? "مربوط ✓ · عندما تكون خارج المنزل يتصل الريموت عبر الإنترنت تلقائياً (مشفّر من طرف لطرف)"
            : "أنشئ قاعدة بيانات Firebase مجانية والصق رابطها هنا، ثم اضغط «ربط» وأنت في المنزل.");
    }

    /** أول اتصال: يطلب الموافقة من التلفاز إن كان الجوال جديداً */
    private void hello() {
        new Thread(() -> {
            String[] r = Net.resolve(this);
            if (r == null) { Net.toast(this, "تعذر الوصول للتلفاز"); return; }
            runOnUiThread(() -> Net.get(this, Net.base(this) + "info", body -> Net.toast(this, "متصل بـ " + r[1] + " ✓")));
        }).start();
    }

    static String daysLabel(int d) {
        return d == 1 ? "يوم واحد" : d == 2 ? "يومان" : d == 7 ? "أسبوع" : "شهر";
    }

    private void showDays() {
        ((Button) findViewById(R.id.btnClipDays)).setText("مدة الحفظ: " + daysLabel(prefs.getInt("clip_days", 2)));
    }

    private void clearClips() {
        SharedPreferences.Editor ed = prefs.edit();
        Map<String, ?> all = prefs.getAll();
        ArrayList<String> keys = new ArrayList<>(all.keySet());
        for (String k : keys) {
            if (!k.startsWith("clip_") || k.endsWith("_time") || k.endsWith("_pinned") || k.equals("clip_days") || k.equals("clip_save")) continue;
            if (prefs.getBoolean(k + "_pinned", false)) continue;
            ed.remove(k).remove(k + "_time").remove(k + "_pinned");
        }
        ed.apply();
        Net.toast(this, "تم المسح");
    }

    private void toggle(int id, final String key, boolean def) {
        Switch s = findViewById(id);
        s.setChecked(prefs.getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(key, on).apply());
    }

    @Override protected void onResume() {
        super.onResume();
        if (Net.configured(this)) { loadApprove(); loadDevices(); loadCleanStatus(); loadMirrorStatus(); }
    }

    private void loadMirrorStatus() {
        Net.get(this, Net.base(this) + "mirror/status", body -> {
            String[] p = body.trim().split("\\|");
            boolean always = p.length > 0 && "1".equals(p[0]);
            boolean active = p.length > 1 && "1".equals(p[1]);
            Switch s = findViewById(R.id.swMirrorAlways);
            s.setOnCheckedChangeListener(null);
            s.setChecked(always);
            s.setOnCheckedChangeListener((v, on) -> {
                if (!Net.configured(this)) { Net.toast(this, "اتصل بالتلفاز أولاً"); return; }
                Net.get(this, Net.base(this) + (on ? "mirror/auto?on=1" : "mirror/stop"), b -> loadMirrorStatus());
            });
            ((TextView) findViewById(R.id.mirrorStatusText)).setText(
                active ? "يعمل الآن بجودة عالية مع الصوت" : always ? "مفعّل دائم · سيبدأ تلقائياً على التلفاز" : "متوقف · فعّله ليبقى جاهزاً دائماً");
        });
    }

    private void loadCleanStatus() {
        Net.get(this, Net.base(this) + "cache/status", body -> {
            String t = body.trim();
            ((TextView) findViewById(R.id.cleanStatusText)).setText(
                t.isEmpty() ? "تنظيف تلقائي يومي لذاكرة التخزين المؤقت والملفات الزائدة" : t);
        });
    }

    private void loadApprove() {
        final Switch s = findViewById(R.id.swApprove);
        s.setOnCheckedChangeListener(null);
        Net.get(this, Net.base(this) + "approve/get", body -> {
            s.setChecked("1".equals(body.trim()));
            s.setOnCheckedChangeListener((v, on) -> Net.get(this, Net.base(this) + "approve/set?on=" + (on ? 1 : 0), r -> {}));
        });
    }

    private void loadDevices() {
        Net.get(this, Net.base(this) + "devices", body -> {
            android.widget.LinearLayout box = findViewById(R.id.devicesList);
            box.removeAllViews();
            float d = getResources().getDisplayMetrics().density;
            for (String line : body.split("\n")) {
                int bar = line.indexOf('|');
                if (bar <= 0) continue;
                final String id = line.substring(0, bar), name = line.substring(bar + 1);
                android.widget.LinearLayout row = new android.widget.LinearLayout(this);
                row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(0, (int) (6 * d), 0, (int) (6 * d));
                TextView t = new TextView(this);
                t.setText(name);
                t.setTextColor(0xFFE4E4E7);
                t.setTextSize(14);
                android.widget.LinearLayout.LayoutParams tlp = new android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                t.setLayoutParams(tlp);
                row.addView(t);
                Button b = new Button(this);
                b.setText("إلغاء السماح");
                b.setTextSize(12);
                b.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("إلغاء سماح «" + name + "»؟")
                    .setPositiveButton("إلغاء السماح", (dd, w) -> Net.get(this, Net.base(this) + "devices/remove?id=" + Net.q(id), r -> loadDevices()))
                    .setNegativeButton("تراجع", null).show());
                row.addView(b);
                box.addView(row);
            }
            if (box.getChildCount() == 0) {
                TextView t = new TextView(this);
                t.setText("لا توجد أجهزة مسموحة بعد");
                t.setTextColor(0xFF9CA3AF);
                t.setTextSize(13);
                box.addView(t);
            }
        });
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BACKGROUND && res == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            Uploader.background(this, uri);
        }
    }
}
