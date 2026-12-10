package com.apptv.remote;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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

public class MainActivity extends Activity {
    private EditText ipInput, urlInput;
    private static final int PICK_FILE = 1;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("Settings", Context.MODE_PRIVATE);
        ipInput = findViewById(R.id.ipInput);
        urlInput = findViewById(R.id.urlInput);

        String savedIp = prefs.getString("tv_ip", "192.168.8.15");
        if (!savedIp.isEmpty()) ipInput.setText(savedIp);

        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.addPrimaryClipChangedListener(new android.content.ClipboardManager.OnPrimaryClipChangedListener() {
            public void onPrimaryClipChanged() {
                android.content.ClipboardManager c = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (c.hasPrimaryClip() && c.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = c.getPrimaryClip().getItemAt(0).getText();
                    if (cs != null) {
                        String text = cs.toString();
                        long time = System.currentTimeMillis();
                        prefs.edit().putString("clip_" + time, text).apply();
                        prefs.edit().putLong("clip_" + time + "_time", time).apply();
                    }
                }
            }
        });

        autoConnectToTv(savedIp);

        findViewById(R.id.btnSaveIp).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putString("tv_ip", ipInput.getText().toString().trim()).apply();
                Toast.makeText(MainActivity.this, "تم حفظ الـ IP", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btnRefreshIp).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String ip = ipInput.getText().toString().trim();
                prefs.edit().putString("tv_ip", ip).apply();
                new Thread(new Runnable() {
                    public void run() {
                        final String res = RemoteClient.requestText(ip, "/ping");
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if ("PONG".equals(res)) {
                                    Toast.makeText(MainActivity.this, "متصل بالتلفاز (محلي + 4G) ✅", Toast.LENGTH_SHORT).show();
                                } else if (res != null) {
                                    Toast.makeText(MainActivity.this, "متصل عن بُعد عبر السحابة ☁️", Toast.LENGTH_SHORT).show();
                                } else {
                                    Toast.makeText(MainActivity.this, "تعذر الوصول للتلفاز؛ تأكد أنه متصل بالإنترنت", Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
                    }
                }).start();
            }
        });

        findViewById(R.id.btnUp).setOnClickListener(new Click("key", "UP"));
        findViewById(R.id.btnDown).setOnClickListener(new Click("key", "DOWN"));
        findViewById(R.id.btnLeft).setOnClickListener(new Click("key", "LEFT"));
        findViewById(R.id.btnRight).setOnClickListener(new Click("key", "RIGHT"));
        findViewById(R.id.btnOk).setOnClickListener(new Click("key", "OK"));
        findViewById(R.id.btnHome).setOnClickListener(new Click("key", "HOME"));
        findViewById(R.id.btnRecent).setOnClickListener(new Click("key", "RECENT"));
        findViewById(R.id.btnBack).setOnClickListener(new Click("key", "BACK"));
        findViewById(R.id.btnVolUp).setOnClickListener(new Click("volume", "up"));
        findViewById(R.id.btnVolDown).setOnClickListener(new Click("volume", "down"));
        findViewById(R.id.btnMute).setOnClickListener(new Click("volume", "mute"));
        findViewById(R.id.btnPrev).setOnClickListener(new Click("media", "prev"));
        findViewById(R.id.btnPlayPause).setOnClickListener(new Click("media", "playpause"));
        findViewById(R.id.btnNext).setOnClickListener(new Click("media", "next"));

        findViewById(R.id.btnMouse).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sendCommand(ipInput.getText().toString().trim(), "mouse", "");
            }
        });

        findViewById(R.id.btnType).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, TypeActivity.class);
                i.putExtra("ip", ipInput.getText().toString().trim());
                startActivity(i);
            }
        });

        findViewById(R.id.sendUrlBtn).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                String url = urlInput.getText().toString().trim();
                if (!url.isEmpty()) sendUrl(ip, url);
                else Toast.makeText(MainActivity.this, "أدخل الرابط", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.sendFileBtn).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*");
                startActivityForResult(i, PICK_FILE);
            }
        });

        findViewById(R.id.btnFiles).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, FileBrowserActivity.class);
                i.putExtra("ip", ipInput.getText().toString().trim());
                startActivity(i);
            }
        });

        findViewById(R.id.btnScreen).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, ScreenViewActivity.class);
                i.putExtra("ip", ipInput.getText().toString().trim());
                startActivity(i);
            }
        });

        findViewById(R.id.btnSettings).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
    }

    class Click implements View.OnClickListener {
        String t, v;
        Click(String t, String v) { this.t = t; this.v = v; }
        public void onClick(View view) {
            sendCommand(ipInput.getText().toString().trim(), t, v);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_FILE && res == RESULT_OK && data != null) {
            String ip = ipInput.getText().toString().trim();
            if (!ip.isEmpty()) sendFile(ip, data.getData(), data.getData().getLastPathSegment());
        }
    }

    private void sendCommand(final String ip, final String type, final String val) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    RemoteClient.requestText(ip, "/" + type + "?v=" + URLEncoder.encode(val, "UTF-8"));
                } catch (Exception ignored) {}
            }
        }).start();
    }

    private void sendUrl(final String ip, final String url) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String r = RemoteClient.requestText(ip, "/open?url=" + URLEncoder.encode(url, "UTF-8"));
                    if (r != null) {
                        runOnUiThread(new Runnable() {
                            public void run() { Toast.makeText(MainActivity.this, "تم!", Toast.LENGTH_SHORT).show(); }
                        });
                    }
                } catch (Exception ignored) {}
            }
        }).start();
    }

    private void sendFile(final String ip, final Uri uri, final String name) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    URL u = new URL("http://" + ip + ":8080/upload");
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setRequestProperty("X-Filename", name != null ? name : "file");
                    InputStream is = getContentResolver().openInputStream(uri);
                    OutputStream os = c.getOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                    os.close();
                    is.close();
                    if (c.getResponseCode() == 200) {
                        runOnUiThread(new Runnable() {
                            public void run() { Toast.makeText(MainActivity.this, "تم!", Toast.LENGTH_SHORT).show(); }
                        });
                    }
                    c.disconnect();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() { Toast.makeText(MainActivity.this, "رفع الملفات الكبيرة يتطلب الواي فاي المحلي", Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }).start();
    }

    private void autoConnectToTv(final String ip) {
        if (ip == null || ip.trim().isEmpty()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result = RemoteClient.requestText(ip.trim(), "/ping");
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if ("PONG".equals(result)) {
                            Toast.makeText(MainActivity.this, "تم الاتصال بالتلفاز", Toast.LENGTH_SHORT).show();
                        } else if (result != null) {
                            Toast.makeText(MainActivity.this, "تم إرسال محاولة الاتصال عبر السحابة", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }, "TV-Auto-Connect").start();
    }

}
