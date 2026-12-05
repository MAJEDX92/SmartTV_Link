package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.Collections;

public class FileBrowserActivity extends Activity {
    private static final String ROOT = "Download/TV_Inbox";
    private String currentPath = ROOT;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.header(this, "ملفات التلفاز", currentPath);
        Ui.action(this, R.drawable.ic_refresh, v -> load());
        list = findViewById(R.id.listContainer);
        load();
    }

    // الرجوع يصعد مجلداً واحداً قبل الإغلاق
    @Override public void onBackPressed() {
        if (currentPath.equals(ROOT) || !currentPath.contains("/")) { super.onBackPressed(); return; }
        currentPath = currentPath.substring(0, currentPath.lastIndexOf('/'));
        load();
    }

    private String child(String name) { return currentPath + "/" + name; }

    private void load() {
        Ui.subtitle(this, currentPath);
        Net.get(this, Net.base(this) + "list?path=" + Net.q(currentPath), this::render);
    }

    private void render(String body) {
        list.removeAllViews();
        ArrayList<String> dirs = new ArrayList<>(), files = new ArrayList<>();
        for (String line : body.split("\n")) {
            int bar = line.indexOf('|');
            if (bar <= 0) continue;
            (line.startsWith("D") ? dirs : files).add(line.substring(bar + 1));
        }
        Collections.sort(dirs, String.CASE_INSENSITIVE_ORDER);
        Collections.sort(files, String.CASE_INSENSITIVE_ORDER);
        Ui.empty(this, dirs.isEmpty() && files.isEmpty() ? "المجلد فارغ\nأرسل ملفات من الجوال لتظهر هنا" : null);
        for (final String d : dirs) {
            View r = Ui.row(this, list, R.drawable.ic_folder, d, null, "›");
            r.setOnClickListener(v -> { currentPath = child(d); load(); });
            r.setOnLongClickListener(v -> { actions(d); return true; });
        }
        for (final String f : files) {
            View r = Ui.row(this, list, R.drawable.ic_file, f, null, null);
            r.setOnClickListener(v -> actions(f));
        }
    }

    private void actions(final String name) {
        new AlertDialog.Builder(this).setTitle(name)
            .setItems(new String[]{"إعادة تسمية", "حذف"}, (d, w) -> { if (w == 0) rename(name); else confirmDelete(name); })
            .show();
    }

    private void confirmDelete(final String name) {
        new AlertDialog.Builder(this).setMessage("حذف «" + name + "» من التلفاز؟")
            .setPositiveButton("حذف", (d, w) -> Net.get(this, Net.base(this) + "delete?path=" + Net.q(child(name)), body -> {
                Net.toast(this, "OK".equals(body.trim()) ? "تم الحذف" : "تعذر الحذف");
                load();
            }))
            .setNegativeButton("إلغاء", null).show();
    }

    private void rename(final String name) {
        final EditText input = new EditText(this);
        input.setText(name);
        new AlertDialog.Builder(this).setTitle("الاسم الجديد").setView(input)
            .setPositiveButton("حفظ", (d, w) -> {
                String nn = input.getText().toString().trim();
                if (nn.isEmpty() || nn.contains("/") || nn.equals(name)) return;
                Net.get(this, Net.base(this) + "rename?from=" + Net.q(child(name)) + "&to=" + Net.q(child(nn)), body -> {
                    Net.toast(this, "OK".equals(body.trim()) ? "تمت إعادة التسمية" : "تعذرت إعادة التسمية");
                    load();
                });
            })
            .setNegativeButton("إلغاء", null).show();
    }
}
