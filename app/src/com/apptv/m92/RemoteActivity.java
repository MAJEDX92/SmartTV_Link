package com.apptv.m92;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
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
        findViewById(R.id.btnUp).setOnClickListener(new Click("key", "UP"));
        findViewById(R.id.btnDown).setOnClickListener(new Click("key", "DOWN"));
        findViewById(R.id.btnLeft).setOnClickListener(new Click("key", "LEFT"));
        findViewById(R.id.btnRight).setOnClickListener(new Click("key", "RIGHT"));
        findViewById(R.id.btnOk).setOnClickListener(new Click("key", "OK"));
        findViewById(R.id.btnBack).setOnClickListener(new Click("key", "BACK"));
        findViewById(R.id.btnHome).setOnClickListener(new Click("key", "HOME"));
        findViewById(R.id.btnRecent).setOnClickListener(new Click("key", "RECENT"));
        findViewById(R.id.btnVolUp).setOnClickListener(new Click("volume", "up"));
        findViewById(R.id.btnVolDown).setOnClickListener(new Click("volume", "down"));
        findViewById(R.id.btnMute).setOnClickListener(new Click("volume", "mute"));
        findViewById(R.id.btnPrev).setOnClickListener(new Click("media", "prev"));
        findViewById(R.id.btnPlayPause).setOnClickListener(new Click("media", "playpause"));
        findViewById(R.id.btnNext).setOnClickListener(new Click("media", "next"));
        findViewById(R.id.sendUrlBtn).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim(), url = urlInput.getText().toString().trim();
                if (!ip.isEmpty() && !url.isEmpty()) sendUrl(ip, url);
                else Toast.makeText(RemoteActivity.this, "أدخل IP والرابط", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.sendFileBtn).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("*/*"); startActivityForResult(i, PICK_FILE); }
        });
        findViewById(R.id.btnFiles).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) { Intent i = new Intent(RemoteActivity.this, FileBrowserActivity.class); i.putExtra("ip", ip); startActivity(i); }
                else Toast.makeText(RemoteActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnScreen).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) { Intent i = new Intent(RemoteActivity.this, ScreenViewActivity.class); i.putExtra("ip", ip); startActivity(i); }
                else Toast.makeText(RemoteActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnBackToMenu).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
    }
    class Click implements View.OnClickListener {
        String t, v;
        Click(String t, String v) { this.t = t; this.v = v; }
        public void onClick(View view) {
            String ip = ipInput.getText().toString().trim();
            if (ip.isEmpty()) { Toast.makeText(RemoteActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show(); return; }
            sendCommand(ip, t, v);
        }
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_FILE && res == RESULT_OK && data != null) {
            String ip = ipInput.getText().toString().trim();
            if (!ip.isEmpty()) sendFile(ip, data.getData(), data.getData().getLastPathSegment());
        }
    }
    private void sendCommand(final String ip, final String type, final String val) {
        new Thread(new Runnable() { public void run() { try {
            URL u = new URL("http://" + ip + ":8080/" + type + "?v=" + URLEncoder.encode(val, "UTF-8"));
            HttpURLConnection c = (HttpURLConnection) u.openConnection(); c.setConnectTimeout(3000); c.getResponseCode();
        } catch (Exception e) { runOnUiThread(new Runnable() { public void run() { Toast.makeText(RemoteActivity.this, "فشل", Toast.LENGTH_SHORT).show(); } }); } } }).start();
    }
    private void sendUrl(final String ip, final String url) {
        new Thread(new Runnable() { public void run() { try {
            URL u = new URL("http://" + ip + ":8080/open?url=" + URLEncoder.encode(url, "UTF-8"));
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            if (c.getResponseCode() == 200) runOnUiThread(new Runnable() { public void run() { Toast.makeText(RemoteActivity.this, "تم!", Toast.LENGTH_SHORT).show(); } });
        } catch (Exception e) { runOnUiThread(new Runnable() { public void run() { Toast.makeText(RemoteActivity.this, "فشل", Toast.LENGTH_SHORT).show(); } }); } } }).start();
    }
    private void sendFile(final String ip, final Uri uri, final String name) {
        new Thread(new Runnable() { public void run() { try {
            URL u = new URL("http://" + ip + ":8080/upload");
            HttpURLConnection c = (HttpURLConnection) u.openConnection(); c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("X-Filename", name != null ? name : "file");
            InputStream is = getContentResolver().openInputStream(uri); OutputStream os = c.getOutputStream();
            byte[] buf = new byte[8192]; int r; while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
            os.close(); is.close();
            if (c.getResponseCode() == 200) runOnUiThread(new Runnable() { public void run() { Toast.makeText(RemoteActivity.this, "تم!", Toast.LENGTH_SHORT).show(); } });
        } catch (Exception e) { runOnUiThread(new Runnable() { public void run() { Toast.makeText(RemoteActivity.this, "فشل", Toast.LENGTH_SHORT).show(); } }); } } }).start();
    }
}
