package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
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
import java.util.ArrayList;
import java.util.List;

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

        findViewById(R.id.btnSaveIp).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                prefs.edit().putString("tv_ip", ip).apply();
                Toast.makeText(MainActivity.this, "تم حفظ الإعدادات", Toast.LENGTH_SHORT).show();
                pingServer(ip, true);
            }
        });

        findViewById(R.id.btnRefreshIp).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String ip = ipInput.getText().toString().trim();
                pingServer(ip, true);
            }
        });

        findViewById(R.id.btnUp).setOnClickListener(new Click("key", "UP"));
        findViewById(R.id.btnDown).setOnClickListener(new Click("key", "DOWN"));
        findViewById(R.id.btnLeft).setOnClickListener(new Click("key", "LEFT"));
        findViewById(R.id.btnRight).setOnClickListener(new Click("key", "RIGHT"));
        findViewById(R.id.btnOk).setOnClickListener(new Click("key", "OK"));
        findViewById(R.id.btnHome).setOnClickListener(new Click("key", "HOME"));
        findViewById(R.id.btnBack).setOnClickListener(new Click("key", "BACK"));
        findViewById(R.id.btnVolUp).setOnClickListener(new Click("volume", "up"));
        findViewById(R.id.btnVolDown).setOnClickListener(new Click("volume", "down"));
        findViewById(R.id.btnMute).setOnClickListener(new Click("volume", "mute"));
        findViewById(R.id.btnPrev).setOnClickListener(new Click("media", "prev"));
        findViewById(R.id.btnPlayPause).setOnClickListener(new Click("media", "playpause"));
        findViewById(R.id.btnNext).setOnClickListener(new Click("media", "next"));

        findViewById(R.id.btnRecent).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openTvAppsDialog();
            }
        });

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
                String url = urlInput.getText().toString().trim();
                if (!url.isEmpty()) sendUrl(ipInput.getText().toString().trim(), url);
                else Toast.makeText(MainActivity.this, "أدخل الرابط أولاً", Toast.LENGTH_SHORT).show();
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

    private void openTvAppsDialog() {
        Toast.makeText(this, "جاري جلب تطبيقات التلفاز...", Toast.LENGTH_SHORT).show();
        final String ip = ipInput.getText().toString().trim();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String raw = RemoteClient.requestText(ip, "/apps");
                final List<String> names = new ArrayList<>();
                final List<String> pkgs = new ArrayList<>();
                if (raw != null && !raw.equals("SENT_CLOUD")) {
                    for (String line : raw.split("\n")) {
                        if (line.contains("|")) {
                            String[] p = line.split("\\|");
                            if (p.length >= 2) {
                                names.add(p[0]);
                                pkgs.add(p[1]);
                            }
                        }
                    }
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (names.isEmpty()) {
                            Toast.makeText(MainActivity.this, "تأكد أن تطبيق التلفاز يعمل", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("تطبيقات التلفاز")
                                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        final String pkg = pkgs.get(which);
                                        new Thread(new Runnable() {
                                            public void run() {
                                                try {
                                                    RemoteClient.requestText(ip, "/launch?pkg=" + URLEncoder.encode(pkg, "UTF-8"));
                                                } catch (Exception ignored) {}
                                            }
                                        }).start();
                                    }
                                })
                                .setNegativeButton("إغلاق", null)
                                .show();
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        startAutoDiscovery();
        pingServer(ipInput.getText().toString().trim(), false);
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
                                            }
                                        }
                                    });
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                } catch (Exception ignored) {
                } finally {
                    if (discoverySocket != null && !discoverySocket.isClosed()) discoverySocket.close();
                }
            }
        }).start();
    }

    private void stopAutoDiscovery() {
        isDiscovering = false;
        if (discoverySocket != null && !discoverySocket.isClosed()) discoverySocket.close();
    }

    private void pingServer(final String ip, final boolean showToast) {
        new Thread(new Runnable() {
            public void run() {
                final String res = RemoteClient.requestText(ip, "/ping");
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (showToast) {
                            if ("PONG".equals(res)) {
                                Toast.makeText(MainActivity.this, "متصل بالتلفاز (محلي + عن بُعد) ✅", Toast.LENGTH_SHORT).show();
                            } else if (res != null) {
                                Toast.makeText(MainActivity.this, "متصل عبر الشبكة السحابية (4G/5G) ☁️", Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(MainActivity.this, "تأكد أن تطبيق التلفاز مفتوح ومتصل بالإنترنت", Toast.LENGTH_SHORT).show();
                            }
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
                            public void run() { Toast.makeText(MainActivity.this, "تم الإرسال!", Toast.LENGTH_SHORT).show(); }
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
                            public void run() { Toast.makeText(MainActivity.this, "تم إرسال الملف!", Toast.LENGTH_SHORT).show(); }
                        });
                    }
                    c.disconnect();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() { Toast.makeText(MainActivity.this, "إرسال الملفات الكبيرة يتطلب نفس شبكة الواي فاي", Toast.LENGTH_SHORT).show(); }
                    });
                }
            }
        }).start();
    }
}
