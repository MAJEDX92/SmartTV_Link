package com.apptv.m92;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class FileBrowserActivity extends Activity {
    private String ip;
    private String currentPath = "Download/TV_Inbox";
    private LinearLayout container;
    private TextView pathText;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_files);
        ip = getIntent().getStringExtra("ip");
        container = findViewById(R.id.filesContainer);
        pathText = findViewById(R.id.pathText);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        loadFiles();
    }

    private void loadFiles() {
        pathText.setText(currentPath);
        container.removeAllViews();
        new Thread(() -> {
            try {
                URL u = new URL("http://" + ip + ":8080/list?path=" + URLEncoder.encode(currentPath, "UTF-8"));
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(3000);
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()));
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = r.readLine()) != null) sb.append(line).append("\n");
                r.close();
                final String[] items = sb.toString().split("\n");
                runOnUiThread(() -> renderList(items));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "فشل تحميل الملفات", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void renderList(String[] items) {
        for (String it : items) {
            if (it.trim().isEmpty()) continue;
            String[] parts = it.split("\\|");
            if (parts.length < 2) continue;
            final String type = parts[0];
            final String name = parts[1];
            TextView tv = new TextView(this);
            tv.setText((type.equals("D") ? "📁 " : "📄 ") + name);
            tv.setTextColor(0xFFF8FAFC);
            tv.setTextSize(16f);
            tv.setPadding(16, 16, 16, 16);
            tv.setGravity(Gravity.START);
            tv.setBackgroundColor(0xFF1E293B);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, 6); tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> {
                if (type.equals("D")) {
                    currentPath = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
                    loadFiles();
                } else {
                    showFileActions(name);
                }
            });
            container.addView(tv);
        }
    }

    private void showFileActions(final String name) {
        new AlertDialog.Builder(this)
            .setTitle(name)
            .setItems(new String[]{"حذف", "إعادة تسمية", "إلغاء"}, (d, w) -> {
                if (w == 0) handleDeleteAction(name);
                else if (w == 1) renameAction(name);
            }).show();
    }

    private void handleDeleteAction(final String name) {
        final String full = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
        new Thread(() -> { try {
            URL u = new URL("http://" + ip + ":8080/delete?path=" + URLEncoder.encode(full, "UTF-8"));
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            if (c.getResponseCode() == 200) runOnUiThread(() -> { Toast.makeText(this, "تم الحذف", Toast.LENGTH_SHORT).show(); loadFiles(); });
        } catch (Exception e) {} }).start();
    }

    private void renameAction(final String name) {
        final EditText input = new EditText(this);
        input.setText(name);
        new AlertDialog.Builder(this).setTitle("الاسم الجديد").setView(input)
            .setPositiveButton("حفظ", (d, w) -> {
                final String newName = input.getText().toString().trim();
                if (newName.isEmpty()) return;
                final String from = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
                final String to = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + newName;
                new Thread(() -> { try {
                    URL u = new URL("http://" + ip + ":8080/rename?from=" + URLEncoder.encode(from, "UTF-8") + "&to=" + URLEncoder.encode(to, "UTF-8"));
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    if (c.getResponseCode() == 200) runOnUiThread(() -> { Toast.makeText(this, "تم", Toast.LENGTH_SHORT).show(); loadFiles(); });
                } catch (Exception e) {} }).start();
            }).setNegativeButton("إلغاء", null).show();
    }
}
