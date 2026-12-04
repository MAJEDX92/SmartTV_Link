package com.apptv.remote;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class MainActivity extends Activity {
    private EditText ipInput, urlInput;
    private static final int PICK_FILE_REQUEST = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        ipInput = findViewById(R.id.ipInput);
        urlInput = findViewById(R.id.urlInput);
        Button sendUrlBtn = findViewById(R.id.sendUrlBtn);
        Button sendFileBtn = findViewById(R.id.sendFileBtn);

        sendUrlBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                String url = urlInput.getText().toString().trim();
                if (!ip.isEmpty() && !url.isEmpty()) {
                    sendUrlToTV(ip, url);
                } else {
                    Toast.makeText(MainActivity.this, "الرجاء إدخال IP والرابط", Toast.LENGTH_SHORT).show();
                }
            }
        });

        sendFileBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("*/*");
                startActivityForResult(intent, PICK_FILE_REQUEST);
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FILE_REQUEST && resultCode == RESULT_OK && data != null) {
            String ip = ipInput.getText().toString().trim();
            if (ip.isEmpty()) {
                Toast.makeText(this, "الرجاء إدخال IP التلفاز أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            Uri uri = data.getData();
            String fileName = getFileName(uri);
            sendFileToTV(ip, uri, fileName);
        }
    }

    private String getFileName(Uri uri) {
        String result = uri.getLastPathSegment();
        if (result != null && result.contains("/")) {
            result = result.substring(result.lastIndexOf("/") + 1);
        }
        return result != null ? result : "upload_file";
    }

    private void sendUrlToTV(final String ip, final String videoUrl) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String encodedUrl = URLEncoder.encode(videoUrl, "UTF-8");
                    URL url = new URL("http://" + ip + ":8080/open?url=" + encodedUrl);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(5000);
                    if (conn.getResponseCode() == 200) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() { Toast.makeText(MainActivity.this, "تم إرسال الرابط!", Toast.LENGTH_SHORT).show(); }
                        });
                    }
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() { Toast.makeText(MainActivity.this, "فشل الاتصال بالتلفاز", Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }).start();
    }

    private void sendFileToTV(final String ip, final Uri fileUri, final String fileName) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    URL url = new URL("http://" + ip + ":8080/upload");
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setDoOutput(true);
                    conn.setRequestProperty("X-Filename", fileName);
                    conn.setRequestProperty("Content-Type", "application/octet-stream");

                    InputStream is = getContentResolver().openInputStream(fileUri);
                    OutputStream os = conn.getOutputStream();
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = is.read(buffer)) != -1) {
                        os.write(buffer, 0, read);
                    }
                    os.close();
                    is.close();

                    if (conn.getResponseCode() == 200) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() { Toast.makeText(MainActivity.this, "تم إرسال الملف!", Toast.LENGTH_SHORT).show(); }
                        });
                    }
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() { Toast.makeText(MainActivity.this, "فشل إرسال الملف", Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }).start();
    }
}
