package com.apptv.remote;

import android.app.Activity;
import android.content.ClipboardManager;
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
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class MainActivity extends Activity {
    private EditText ipInput, urlInput;
    private static final int PICK_FILE = 1;
    private SharedPreferences prefs;
    private volatile boolean isDiscovering = false;
    private DatagramSocket discoverySocket;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("Settings", Context.MODE_PRIVATE);
        ipInput = findViewById(R.id.ipInput);
        urlInput = findViewById(R.id.urlInput);

        String savedIp = prefs.getString("tv_ip", "192.168.8.15");
        if (!savedIp.isEmpty()) ipInput.setText(savedIp);

        // حفظ الحافظة تلقائياً
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.addPrimaryClipChangedListener(new ClipboardManager.OnPrimaryClipChangedListener() {
            public void onPrimaryClipChanged() {
                ClipboardManager c = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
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

        // زر حفظ IP وفحص الاتصال فوراً
        findViewById(R.id.btnSaveIp).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (ip.isEmpty()) {
                    Toast.makeText(MainActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.edit().putString("tv_ip", ip).apply();
                Toast.makeText(MainActivity.this, "تم حفظ الـ IP: " + ip, Toast.LENGTH_SHORT).show();
                pingServer(ip, false);
            }
        });

        // زر تحديث / فحص الاتصال والبحث عن التلفاز
        findViewById(R.id.btnRefreshIp).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) {
                    pingServer(ip, true);
                } else {
                    Toast.makeText(MainActivity.this, "جاري البحث التلقائي عن التلفاز...", Toast.LENGTH_SHORT).show();
                }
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
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) sendCommand(ip, "mouse", "");
                else Toast.makeText(MainActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnType).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) {
                    Intent i = new Intent(MainActivity.this, TypeActivity.class);
                    i.putExtra("ip", ip);
                    startActivity(i);
                } else Toast.makeText(MainActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.sendUrlBtn).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                String url = urlInput.getText().toString().trim();
                if (!ip.isEmpty() && !url.isEmpty()) sendUrl(ip, url);
                else Toast.makeText(MainActivity.this, "أدخل IP والرابط", Toast.LENGTH_SHORT).show();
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
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) {
                    Intent i = new Intent(MainActivity.this, FileBrowserActivity.class);
                    i.putExtra("ip", ip);
                    startActivity(i);
                } else Toast.makeText(MainActivity.this, "أدخل IP", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnScreen).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                if (!ip.isEmpty()) {
                    Intent i = new Intent(MainActivity.this, ScreenViewActivity.class);
                    i.putExtra("ip", ip);
                    startActivity(i);
                } else Toast.makeText(MainActivity.this, "أدخل IP", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btnSettings).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        startAutoDiscovery();
        String currentIp = ipInput.getText().toString().trim();
        if (!currentIp.isEmpty()) {
            pingServer(currentIp, false);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopAutoDiscovery();
    }

    private void startAutoDiscovery() {
        if (isDiscovering) return;
        isDiscovering = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    discoverySocket = new DatagramSocket(8888);
                    discoverySocket.setBroadcast(true);
                    discoverySocket.setSoTimeout(4000);
                    byte[] buf = new byte[256];

                    while (isDiscovering) {
                        try {
                            DatagramPacket packet = new DatagramPacket(buf, buf.length);
                            discoverySocket.receive(packet);
                            String msg = new String(packet.getData(), 0, packet.getLength(), "UTF-8");
                            if (msg.startsWith("SMARTTV_LINK_SERVER:")) {
                                final String detectedIp = packet.getAddress().getHostAddress();
                                if (detectedIp != null) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            String oldIp = ipInput.getText().toString().trim();
                                            if (!detectedIp.equals(oldIp)) {
                                                ipInput.setText(detectedIp);
                                                prefs.edit().putString("tv_ip", detectedIp).apply();
                                                Toast.makeText(MainActivity.this, "تم اكتشاف التلفاز تلقائياً: " + detectedIp, Toast.LENGTH_SHORT).show();
                                            }
                                        }
                                    });
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                } catch (Exception ignored) {
                } finally {
                    if (discoverySocket != null && !discoverySocket.isClosed()) {
                        discoverySocket.close();
                    }
                }
            }
        }).start();
    }

    private void stopAutoDiscovery() {
        isDiscovering = false;
        if (discoverySocket != null && !discoverySocket.isClosed()) {
            discoverySocket.close();
        }
    }

    private void pingServer(final String ip, final boolean showFailToast) {
        new Thread(new Runnable() {
            public void run() {
                boolean ok = false;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("http://" + ip + ":8080/ping").openConnection();
                    c.setConnectTimeout(1500);
                    c.setReadTimeout(1500);
                    ok = (c.getResponseCode() == 200);
                    c.disconnect();
                } catch (Exception ignored) {}
                final boolean connected = ok;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (connected) {
                            Toast.makeText(MainActivity.this, "متصل بالخادم (" + ip + ")", Toast.LENGTH_SHORT).show();
                        } else if (showFailToast) {
                            Toast.makeText(MainActivity.this, "الخادم غير متصل بـ IP (" + ip + ") - جاري البحث التلقائي...", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    class Click implements View.OnClickListener {
        String t, v;
        Click(String t, String v) { this.t = t; this.v = v; }
        public void onClick(View view) {
            String ip = ipInput.getText().toString().trim();
            if (!ip.isEmpty()) sendCommand(ip, t, v);
            else Toast.makeText(MainActivity.this, "أدخل IP أولاً", Toast.LENGTH_SHORT).show();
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
                    HttpURLConnection c = (HttpURLConnection) new URL("http://" + ip + ":8080/" + type + "?v=" + URLEncoder.encode(val, "UTF-8")).openConnection();
                    c.setConnectTimeout(2000);
                    c.setReadTimeout(2000);
                    c.getInputStream().close();
                    c.disconnect();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "الخادم غير متصل بـ IP", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void sendUrl(final String ip, final String url) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    URL u = new URL("http://" + ip + ":8080/open?url=" + URLEncoder.encode(url, "UTF-8"));
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setConnectTimeout(3000);
                    if (c.getResponseCode() == 200) {
                        runOnUiThread(new Runnable() {
                            public void run() {
                                Toast.makeText(MainActivity.this, "تم!", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                    c.disconnect();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "الخادم غير متصل بـ IP", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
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
                            public void run() {
                                Toast.makeText(MainActivity.this, "تم!", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                    c.disconnect();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "الخادم غير متصل بـ IP", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }
}
