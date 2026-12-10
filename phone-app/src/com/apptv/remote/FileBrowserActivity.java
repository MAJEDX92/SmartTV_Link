package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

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
                    URL u = new URL("http://" + ip + ":8080/list?path=" + URLEncoder.encode(currentPath, "UTF-8"));
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setConnectTimeout(3000);
                    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line).append("\n");
                    r.close();
                    final String[] items = sb.toString().split("\n");
                    runOnUiThread(new Runnable() {
                        public void run() {
                            renderItems(items);
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(FileBrowserActivity.this, "تعذر جلب الملفات من الخادم", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private boolean isMediaFolder() {
        String p = currentPath.toLowerCase();
        return p.endsWith("/videos") || p.endsWith("/pictures") || p.endsWith("/music") || p.endsWith("/documents")
                || p.contains("/videos/") || p.contains("/pictures/") || p.contains("/music/") || p.contains("/documents/");
    }

    private void renderItems(String[] items) {
        List<String[]> validItems = new ArrayList<>();
        for (String it : items) {
            if (it.trim().isEmpty()) continue;
            String[] parts = it.split("\\|");
            if (parts.length >= 2) validItems.add(parts);
        }

        if (isMediaFolder()) {
            renderAsGrid(validItems);
        } else {
            renderAsList(validItems);
        }
    }

    private void renderAsList(List<String[]> items) {
        for (String[] parts : items) {
            final String type = parts[0], name = parts[1];
            TextView tv = new TextView(this);
            tv.setText((type.equals("D") ? "📁  " : getFileIcon(name) + "  ") + name);
            tv.setTextColor(0xFFF8FAFC);
            tv.setTextSize(16f);
            tv.setPadding(24, 24, 24, 24);
            tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF1E293B);
            bg.setCornerRadius(16f);
            tv.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 0, 12);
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

    private void renderAsGrid(List<String[]> items) {
        int columns = 2;
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(columns);
        grid.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int cardMargin = 10;
        int cardWidth = (screenWidth - 64 - (columns * cardMargin * 2)) / columns;

        for (String[] parts : items) {
            final String type = parts[0], name = parts[1];

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            card.setPadding(16, 28, 16, 24);

            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(0xFF1E293B);
            cardBg.setCornerRadius(20f);
            cardBg.setStroke(2, 0xFF334155);
            card.setBackground(cardBg);

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cardWidth;
            glp.height = GridLayout.LayoutParams.WRAP_CONTENT;
            glp.setMargins(cardMargin, cardMargin, cardMargin, cardMargin);
            card.setLayoutParams(glp);

            TextView iconView = new TextView(this);
            iconView.setText(type.equals("D") ? "📁" : getFileIcon(name));
            iconView.setTextSize(34f);
            iconView.setGravity(Gravity.CENTER);
            card.addView(iconView);

            TextView nameView = new TextView(this);
            nameView.setText(name);
            nameView.setTextColor(0xFFF8FAFC);
            nameView.setTextSize(13.5f);
            nameView.setGravity(Gravity.CENTER);
            nameView.setMaxLines(2);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            nameView.setPadding(0, 12, 0, 0);
            card.addView(nameView);

            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (type.equals("D")) {
                        currentPath = (currentPath.endsWith("/") ? currentPath : currentPath + "/") + name;
                        loadFiles();
                    } else {
                        showFileActions(name);
                    }
                }
            });

            grid.addView(card);
        }

        container.addView(grid);
    }

    private String getFileIcon(String name) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi") || lower.endsWith(".mov")) {
            return "🎬";
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif")) {
            return "🖼️";
        } else if (lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".aac") || lower.endsWith(".m4a")) {
            return "🎵";
        } else if (lower.endsWith(".pdf") || lower.endsWith(".doc") || lower.endsWith(".docx") || lower.endsWith(".txt")) {
            return "📑";
        }
        return "📄";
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
                    URL u = new URL("http://" + ip + ":8080/delete?path=" + URLEncoder.encode(full, "UTF-8"));
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    if (c.getResponseCode() == 200) {
                        runOnUiThread(new Runnable() {
                            public void run() {
                                Toast.makeText(FileBrowserActivity.this, "تم الحذف", Toast.LENGTH_SHORT).show();
                                loadFiles();
                            }
                        });
                    }
                } catch (Exception e) {}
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
                                    URL u = new URL("http://" + ip + ":8080/rename?from=" + URLEncoder.encode(from, "UTF-8") + "&to=" + URLEncoder.encode(to, "UTF-8"));
                                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                                    if (c.getResponseCode() == 200) {
                                        runOnUiThread(new Runnable() {
                                            public void run() {
                                                Toast.makeText(FileBrowserActivity.this, "تم", Toast.LENGTH_SHORT).show();
                                                loadFiles();
                                            }
                                        });
                                    }
                                } catch (Exception e) {}
                            }
                        }).start();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }
}
