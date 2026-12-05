package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

public class FileBrowserActivity extends Activity {
    private static final String ROOT = "Download/TV_Inbox";
    private String ip;
    private String currentPath = ROOT;
    private LinearLayout container;
    private TextView pathText;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_files);
        ip = getIntent().getStringExtra("ip");
        container = findViewById(R.id.filesContainer);
        pathText = findViewById(R.id.pathText);
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onBackPressed(); } });
        loadFiles();
    }

    // زر الرجوع يصعد مجلداً واحداً قبل أن يغلق الشاشة
    @Override public void onBackPressed() {
        if (currentPath.equals(ROOT) || !currentPath.contains("/")) { super.onBackPressed(); return; }
        currentPath = currentPath.substring(0, currentPath.lastIndexOf('/'));
        loadFiles();
    }

    private String child(String name) { return currentPath + "/" + name; }

    private String q(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }

    private void loadFiles() {
        pathText.setText(currentPath);
        container.removeAllViews();
        Net.get(this, "http://" + ip + ":8080/list?path=" + q(currentPath), new Net.Result() {
            public void done(String body) { renderList(body.split("\n")); }
        });
    }

    private void renderList(String[] lines) {
        container.removeAllViews();
        ArrayList<String[]> items = new ArrayList<>();
        for (String it : lines) {
            int bar = it.indexOf('|');
            if (bar <= 0) continue;
            items.add(new String[]{it.substring(0, bar), it.substring(bar + 1)});
        }
        // المجلدات أولاً ثم الملفات، أبجدياً
        Collections.sort(items, new Comparator<String[]>() { public int compare(String[] a, String[] b) {
            if (!a[0].equals(b[0])) return a[0].equals("D") ? -1 : 1;
            return a[1].compareToIgnoreCase(b[1]);
        }});
        if (items.isEmpty()) {
            TextView tv = new TextView(this); tv.setText("المجلد فارغ"); tv.setTextColor(0xFF94A3B8); tv.setPadding(16, 16, 16, 16);
            container.addView(tv);
            return;
        }
        for (String[] it : items) {
            final boolean dir = it[0].equals("D");
            final String name = it[1];
            TextView tv = new TextView(this);
            tv.setText((dir ? "📁 " : "📄 ") + name);
            tv.setTextColor(0xFFF8FAFC); tv.setTextSize(16f); tv.setPadding(16, 16, 16, 16);
            tv.setGravity(Gravity.START); tv.setBackgroundColor(0xFF1E293B);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, 6); tv.setLayoutParams(lp);
            tv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (dir) { currentPath = child(name); loadFiles(); } else showActions(name);
            }});
            tv.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { showActions(name); return true; } });
            container.addView(tv);
        }
    }

    private void showActions(final String name) {
        new AlertDialog.Builder(this).setTitle(name)
            .setItems(new String[]{"حذف", "إعادة تسمية", "إلغاء"}, new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                if (w == 0) confirmDelete(name); else if (w == 1) rename(name);
            }}).show();
    }

    private void confirmDelete(final String name) {
        new AlertDialog.Builder(this).setMessage("حذف " + name + "؟")
            .setPositiveButton("حذف", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                Net.get(FileBrowserActivity.this, "http://" + ip + ":8080/delete?path=" + q(child(name)), new Net.Result() {
                    public void done(String body) {
                        Toast.makeText(FileBrowserActivity.this, "OK".equals(body.trim()) ? "تم الحذف" : "تعذر الحذف (المجلد ليس فارغاً؟)", Toast.LENGTH_SHORT).show();
                        loadFiles();
                    }
                });
            }}).setNegativeButton("إلغاء", null).show();
    }

    private void rename(final String name) {
        final EditText input = new EditText(this);
        input.setText(name);
        new AlertDialog.Builder(this).setTitle("الاسم الجديد").setView(input)
            .setPositiveButton("حفظ", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                String nn = input.getText().toString().trim();
                if (nn.isEmpty() || nn.contains("/") || nn.equals(name)) return;
                Net.get(FileBrowserActivity.this, "http://" + ip + ":8080/rename?from=" + q(child(name)) + "&to=" + q(child(nn)), new Net.Result() {
                    public void done(String body) {
                        Toast.makeText(FileBrowserActivity.this, "OK".equals(body.trim()) ? "تمت إعادة التسمية" : "تعذرت إعادة التسمية", Toast.LENGTH_SHORT).show();
                        loadFiles();
                    }
                });
            }}).setNegativeButton("إلغاء", null).show();
    }
}
