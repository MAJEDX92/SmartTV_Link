package com.apptv.remote;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private EditText ipInput, urlInput;
    private SharedPreferences prefs;
    private boolean uploading = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("Settings", Context.MODE_PRIVATE);
        ipInput = findViewById(R.id.ipInput);
        urlInput = findViewById(R.id.urlInput);
        ipInput.setText(prefs.getString("tv_ip", ""));

        findViewById(R.id.btnSaveIp).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("tv_ip", ipInput.getText().toString().trim()).apply();
            Toast.makeText(MainActivity.this, "تم حفظ الـ IP", Toast.LENGTH_SHORT).show();
        }});

        bind(R.id.btnUp, "key", "UP"); bind(R.id.btnDown, "key", "DOWN");
        bind(R.id.btnLeft, "key", "LEFT"); bind(R.id.btnRight, "key", "RIGHT");
        bind(R.id.btnOk, "key", "OK"); bind(R.id.btnBack, "key", "BACK");
        bind(R.id.btnHome, "key", "HOME"); bind(R.id.btnRecent, "key", "RECENT");
        bind(R.id.btnVolUp, "volume", "up"); bind(R.id.btnVolDown, "volume", "down");
        bind(R.id.btnMute, "volume", "mute");
        bind(R.id.btnPrev, "media", "prev"); bind(R.id.btnPlayPause, "media", "playpause");
        bind(R.id.btnNext, "media", "next");

        openWithIp(R.id.btnMouse, TouchpadActivity.class);
        openWithIp(R.id.btnType, TypeActivity.class);
        openWithIp(R.id.btnFiles, FileBrowserActivity.class);
        openWithIp(R.id.btnScreen, ScreenViewActivity.class);

        findViewById(R.id.sendUrlBtn).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String ip = ip(), url = urlInput.getText().toString().trim();
            if (ip == null) return;
            if (url.isEmpty()) { Toast.makeText(MainActivity.this, "أدخل الرابط", Toast.LENGTH_SHORT).show(); return; }
            if (!url.contains("://")) url = "https://" + url;
            try {
                Net.get(MainActivity.this, "http://" + ip + ":8080/open?url=" + URLEncoder.encode(url, "UTF-8"), new Net.Result() {
                    public void done(String body) { Toast.makeText(MainActivity.this, "تم فتح الرابط", Toast.LENGTH_SHORT).show(); }
                });
            } catch (Exception e) {}
        }});

        findViewById(R.id.sendFileBtn).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (ip() == null) return;
            if (uploading) { Toast.makeText(MainActivity.this, "جاري إرسال ملف...", Toast.LENGTH_SHORT).show(); return; }
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, PICK_FILE);
        }});

        findViewById(R.id.btnSettings).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
        }});
    }

    // أندرويد 10+ يسمح بقراءة الحافظة فقط والتطبيق في الواجهة ومركّز عليه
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
            prefs.edit().putString("last_clip", text)
                    .putString("clip_" + t, text)
                    .putLong("clip_" + t + "_time", t).apply();
        } catch (Exception e) {}
    }

    private String ip() {
        String ip = ipInput.getText().toString().trim();
        if (ip.isEmpty()) { Toast.makeText(this, "أدخل IP التلفاز أولاً", Toast.LENGTH_SHORT).show(); return null; }
        if (!ip.equals(prefs.getString("tv_ip", ""))) prefs.edit().putString("tv_ip", ip).apply();
        return ip;
    }

    private void bind(int id, final String type, final String val) {
        findViewById(id).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String ip = ip(); if (ip == null) return;
            try { Net.get(MainActivity.this, "http://" + ip + ":8080/" + type + "?v=" + URLEncoder.encode(val, "UTF-8"), null); }
            catch (Exception e) {}
        }});
    }

    private void openWithIp(int id, final Class<?> cls) {
        findViewById(id).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String ip = ip(); if (ip == null) return;
            Intent i = new Intent(MainActivity.this, cls);
            i.putExtra("ip", ip);
            startActivity(i);
        }});
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_FILE && res == RESULT_OK && data != null && data.getData() != null) {
            String ip = ip();
            if (ip != null) sendFile(ip, data.getData());
        }
    }

    /** الاسم الحقيقي للملف والحجم من مزوّد المحتوى (بدل getLastPathSegment). */
    private String[] fileInfo(Uri uri) {
        String name = "file", size = "-1";
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0 && c.getString(n) != null) name = c.getString(n);
                if (s >= 0 && !c.isNull(s)) size = String.valueOf(c.getLong(s));
            }
        } catch (Exception e) {
        } finally { if (c != null) c.close(); }
        return new String[]{name, size};
    }

    private void sendFile(final String ip, final Uri uri) {
        final String[] info = fileInfo(uri);
        uploading = true;
        Toast.makeText(this, "جاري إرسال " + info[0], Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() { public void run() {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("http://" + ip + ":8080/upload").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(5000);
                // الاسم مُرمّز حتى تعمل الأسماء العربية داخل ترويسة HTTP
                c.setRequestProperty("X-Filename", URLEncoder.encode(info[0], "UTF-8"));
                long size = Long.parseLong(info[1]);
                // بث مباشر بدل تحميل الملف كاملاً في الذاكرة
                if (size >= 0 && size <= Integer.MAX_VALUE) c.setFixedLengthStreamingMode((int) size);
                // الحجم غير معروف: نترك الاتصال يحسبه (خادم التلفاز يحتاج Content-Length)
                InputStream is = getContentResolver().openInputStream(uri);
                OutputStream os = c.getOutputStream();
                byte[] buf = new byte[64 * 1024]; int r;
                while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                os.close(); is.close();
                final int code = c.getResponseCode();
                runOnUiThread(new Runnable() { public void run() {
                    Toast.makeText(MainActivity.this, code == 200 ? "تم إرسال " + info[0] : "فشل الإرسال (" + code + ")", Toast.LENGTH_SHORT).show();
                }});
            } catch (Exception e) {
                Net.fail(MainActivity.this);
            } finally {
                if (c != null) c.disconnect();
                uploading = false;
            }
        }}).start();
    }
}
