package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** سجل الحافظة: النصوص تُحذف بعد يومين إلا المثبّتة. اضغط على نص لإرساله للتلفاز. */
public class ClipboardActivity extends BaseActivity {
    private static final Pattern URL = Pattern.compile("https?://\\S+|www\\.\\S+");
    private SharedPreferences prefs;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.header(this, "الحافظة", "تُحذف بعد " + SettingsActivity.daysLabel(Net.prefs(this).getInt("clip_days", 2)) + " ما عدا المثبّت 📌");
        prefs = Net.prefs(this);
        list = findViewById(R.id.listContainer);
        load();
    }

    private void load() {
        list.removeAllViews();
        long now = System.currentTimeMillis();
        Map<String, ?> all = prefs.getAll();
        ArrayList<String> keys = new ArrayList<>(all.keySet());
        Collections.sort(keys, Collections.reverseOrder()); // الأحدث أولاً
        SharedPreferences.Editor ed = prefs.edit();
        int shown = 0;
        for (final String key : keys) {
            if (!key.startsWith("clip_") || key.endsWith("_time") || key.endsWith("_pinned")) continue;
            Object val = all.get(key);
            if (!(val instanceof String)) continue;
            final String text = (String) val;
            final boolean pinned = prefs.getBoolean(key + "_pinned", false);
            long days = (now - prefs.getLong(key + "_time", 0)) / 86400000L;
            if (!pinned && days >= prefs.getInt("clip_days", 2)) { ed.remove(key).remove(key + "_time").remove(key + "_pinned"); continue; }
            View r = Ui.row(this, list, R.drawable.ic_clipboard, text, null, pinned ? "📌" : null);
            r.setOnClickListener(v -> actions(key, text, pinned));
            shown++;
        }
        ed.apply();
        Ui.empty(this, shown == 0 ? "لا توجد نصوص بعد\nانسخ أي نص ثم افتح التطبيق ليُحفظ هنا" : null);
    }

    private void actions(final String key, final String text, final boolean pinned) {
        final Matcher m = URL.matcher(text);
        final String link = m.find() ? m.group() : null;
        ArrayList<String> items = new ArrayList<>();
        items.add("كتابته على التلفاز");
        if (link != null) items.add("فتح الرابط على التلفاز");
        items.add("نسخ");
        items.add(pinned ? "إلغاء التثبيت" : "تثبيت 📌");
        items.add("حذف");
        new AlertDialog.Builder(this).setTitle(text.length() > 60 ? text.substring(0, 60) + "…" : text)
            .setItems(items.toArray(new String[0]), (d, w) -> {
                String it = items.get(w);
                if (Net.ip(this).isEmpty() && (it.startsWith("كتابته") || it.startsWith("فتح"))) { Net.toast(this, "احفظ IP التلفاز أولاً"); return; }
                if (it.startsWith("كتابته")) {
                    Net.get(this, Net.base(this) + "type?v=" + Net.q(text), body ->
                        Net.toast(this, "NO_FIELD".equals(body.trim()) ? "حدد حقل كتابة على التلفاز أولاً" : "تمت الكتابة"));
                } else if (it.startsWith("فتح")) {
                    String u = link.startsWith("http") ? link : "https://" + link;
                    Net.get(this, Net.base(this) + "open?url=" + Net.q(u), body -> Net.toast(this, "تم فتح الرابط"));
                } else if (it.equals("نسخ")) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
                    prefs.edit().putString("last_clip", text).apply();
                    Net.toast(this, "تم النسخ");
                } else if (it.equals("حذف")) {
                    prefs.edit().remove(key).remove(key + "_time").remove(key + "_pinned").apply();
                    load();
                } else {
                    prefs.edit().putBoolean(key + "_pinned", !pinned).apply();
                    load();
                }
            }).show();
    }
}
