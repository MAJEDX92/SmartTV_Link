package com.apptv.m92;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class RemoteActivity extends Activity {
    private EditText ipInput, urlInput;
    private static final int PICK_FILE = 1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_remote);
        ipInput = findViewById(R.id.ipInput);
        urlInput = findViewById(R.id.urlInput);

        bind(R.id.btnUp, "key", "UP");
        bind(R.id.btnDown, "key", "DOWN");
        bind(R.id.btnLeft, "key", "LEFT");
        bind(R.id.btnRight, "key", "RIGHT");
        bind(R.id.btnOk, "key", "OK");
        bind(R.id.btnBack, "key", "BACK");
        bind(R.id.btnHome, "key", "HOME");
        bind(R.id.btnRecent, "key", "RECENT");
        bind(R.id.btnVolUp, "volume", "up");
        bind(R.id.btnVolDown, "volume", "down");
        bind(R.id.btnMute, "volume", "mute");
        bind(R.id.btnPrev, "media", "prev");
        bind(R.id.btnPlayPause, "media", "playpause");
        bind(R.id.btnNext, "media", "next");

        findViewById(R.id.sendUrlBtn).setOnClickListener(v -> {
            String ip = getIp(), url = urlInput.getText().toString().trim();
            if (!ip.isEmpty() && !url.isEmpty()) sendUrl(ip, url);
            else Toast.makeText(this, "أدخل IP والرابط", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.sendFileBtn).setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("*/*"); startActivityForResult(i, PICK_FILE);
        });
        findViewById(R.id.btnFiles).setOnClickListener(v -> {
            String ip = getIp();
            if (!ip.isEmpty()) { Intent i = new Intent(this, FileBrowserActivity.class); i.putExtra("ip", ip); startActivity(i); }
            else Toast.makeText(this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnScreen).setOnClickListener(v -> {
            String ip = getIp();
            if (!ip.isEmpty()) { Intent i = new Intent(this, ScreenViewActivity.class); i.putExtra("ip", ip); startActivity(i); }
            else Toast.makeText(this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnBackToMenu).setOnClickListener(v -> finish());
    }

    private void bind(int id, final String type, final String val) {
        findViewById(id).setOnClickListener(v -> {
            String ip = getIp();
            if (ip.isEmpty()) { Toast.makeText(this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show(); return; }
            sendCommand(ip, type, val);
        });
    }

    private String getIp() { return ipInput.getText().toString().trim(); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_FILE && res == RESULT_OK && data != null) {
            String ip = getIp();
            if (!ip.isEmpty()) sendFile(ip, data.getData(), data.getData().getLastPathSegment());
        }
    }

    private void sendCommand(String ip, String type, String val) {
        new Thread(() -> { try {
            URL u = new URL("http://" + ip + ":8080/" + type + "?v=" + URLEncoder.encode(val, "UTF-8"));
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(3000);
            c.getResponseCode();
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "فشل", Toast.LENGTH_SHORT).show());
        } }).start();
    }

    private void sendUrl(String ip, String url) {
        new Thread(() -> { try {
            URL u = new URL("http://" + ip + ":8080/open?url=" + URLEncoder.encode(url, "UTF-8"));
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            if (c.getResponseCode() == 200) runOnUiThread(() -> Toast.makeText(this, "تم!", Toast.LENGTH_SHORT).show());
        } catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "فشل", Toast.LENGTH_SHORT).show()); } }).start();
    }

    private void sendFile(String ip, Uri uri, String name) {
        new Thread(() -> { try {
            URL u = new URL("http://" + ip + ":8080/upload");
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("X-Filename", name != null ? name : "file");
            InputStream is = getContentResolver().openInputStream(uri); OutputStream os = c.getOutputStream();
            byte[] buf = new byte[8192]; int r; while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
            os.close(); is.close();
            if (c.getResponseCode() == 200) runOnUiThread(() -> Toast.makeText(this, "تم!", Toast.LENGTH_SHORT).show());
        } catch (Exception e) { runOnUiThread(() -> Toast.makeText(this, "فشل", Toast.LENGTH_SHORT).show()); } }).start();
    }
}
