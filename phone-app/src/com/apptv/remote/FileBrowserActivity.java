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

public class FileBrowserActivity extends Activity {
    private String ip;
    private String currentPath = "Download/TV_Inbox";
    private LinearLayout container;
    private TextView pathText;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_files);
        ip = getIntent().getStringExtra("ip");
        container = findViewById(R.id.filesContainer);
        pathText = findViewById(R.id.pathText);

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!currentPath.equals("Download/TV_Inbox") && currentPath.contains("/")) {
                    currentPath = currentPath.substring(0, currentPath.lastIndexOf("/"));
                    loadFiles();
                } else {
                    finish();
                }
            }
        });
        loadFiles();
    }

    private void loadFiles() {
        pathText.setText(currentPath);
        container.removeAllViews();
        new Thread(new Runnable() {
            public void run() {
                try {
                    String raw = RemoteClient.requestText(ip, "/list?path=" + URLEncoder.encode(currentPath, "UTF-8"));
                    if (raw != null && !raw.equals("SENT_CLOUD")) {
                        final String[] items = raw.split("\n");
                        runOnUiThread(new Runnable() {
                            public void run() { renderList(items); }
                        });
                    }
                } catch (Exception ignored) {}
            }
        }).start();
    }

    private void renderList(String[] items) {
        for (String it : items) {
            if (it.trim().isEmpty()) continue;
            String[] parts = it.split("\\|");
            if (parts.length < 2) continue;
            final String type = parts[0], name = parts[1];
            TextView tv = new TextView(this);
            tv.setText((type.equals("D") ? "📁 " : "📄 ") + name);
            tv.setTextColor(0xFFF8FAFC);
            tv.setTextSize(16f);
            tv.setPadding(16, 16, 16, 16);
            tv.setGravity(Gravity.START);
            tv.setBackgroundColor(0xFF1E293B);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, 6);
            tv.setLayoutParams(lp);
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (type.equals("D")) {
                        currentPath = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
                        loadFiles();
                    } else {
                        showFileActions(name);
                    }
                }
            });
            container.addView(tv);
        }
    }

    private void showFileActions(final String name) {
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(new String[]{"حذف", "إعادة تسمية", "إلغاء"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) handleDeleteAction(name);
                        else if (w == 1) renameAction(name);
                    }
                }).show();
    }

    private void handleDeleteAction(final String name) {
        final String full = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
        new Thread(new Runnable() {
            public void run() {
                try {
                    String res = RemoteClient.requestText(ip, "/delete?path=" + URLEncoder.encode(full, "UTF-8"));
                    if (res != null) {
                        runOnUiThread(new Runnable() {
                            public void run() {
                                Toast.makeText(FileBrowserActivity.this, "تم الحذف", Toast.LENGTH_SHORT).show();
                                loadFiles();
                            }
                        });
                    }
                } catch (Exception ignored) {}
            }
        }).start();
    }

    private void renameAction(final String name) {
        final EditText input = new EditText(this);
        input.setText(name);
        new AlertDialog.Builder(this)
                .setTitle("الاسم الجديد")
                .setView(input)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        final String newName = input.getText().toString().trim();
                        if (newName.isEmpty()) return;
                        final String from = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
                        final String to = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + newName;
                        new Thread(new Runnable() {
                            public void run() {
                                try {
                                    String res = RemoteClient.requestText(ip, "/rename?from=" + URLEncoder.encode(from, "UTF-8") + "&to=" + URLEncoder.encode(to, "UTF-8"));
                                    if (res != null) {
                                        runOnUiThread(new Runnable() {
                                            public void run() {
                                                Toast.makeText(FileBrowserActivity.this, "تم", Toast.LENGTH_SHORT).show();
                                                loadFiles();
                                            }
                                        });
                                    }
                                } catch (Exception ignored) {}
                            }
                        }).start();
                    }
                }).setNegativeButton("إلغاء", null).show();
    }
}
