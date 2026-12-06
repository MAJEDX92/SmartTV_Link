package com.apptv.remote;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;

/** يعرض شاشة التلفاز مع أزرار تنقل سريعة أسفلها. */
public class ScreenViewActivity extends BaseActivity {
    private ImageView img;
    private volatile Bitmap last;
    private volatile boolean running;
    private volatile boolean audioRunning;
    private volatile AudioTrack track;
    private Boolean shownFar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_screen);
        Ui.header(this, "شاشة التلفاز", Net.active(this));
        img = findViewById(R.id.screenImg);
        if (Net.prefs(this).getBoolean("screen_on", true)) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        findViewById(R.id.btnAction).setOnClickListener(v -> saveFrame());
        key(R.id.sBack, "BACK"); key(R.id.sLeft, "LEFT"); key(R.id.sUp, "UP");
        key(R.id.sOk, "OK"); key(R.id.sDown, "DOWN"); key(R.id.sRight, "RIGHT");
    }

    /** حفظ اللقطة الحالية في معرض الجوال */
    private void saveFrame() {
        final Bitmap b = last;
        if (b == null) { Net.toast(this, "لا توجد صورة بعد"); return; }
        if (android.os.Build.VERSION.SDK_INT < 29) { Net.toast(this, "الحفظ يحتاج أندرويد 10 أو أحدث"); return; }
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "TV_" + System.currentTimeMillis() + ".jpg");
            cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Remote M92");
            android.net.Uri uri = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            java.io.OutputStream os = getContentResolver().openOutputStream(uri);
            b.compress(Bitmap.CompressFormat.JPEG, 92, os);
            os.close();
            Net.toast(this, "تم الحفظ في الصور › Remote M92");
        } catch (Exception e) { Net.toast(this, "تعذر الحفظ"); }
    }

    private void key(int id, final String k) {
        findViewById(id).setOnClickListener(v -> { Ui.haptic(v); Net.send(this, Net.base(this) + "key?v=" + k); });
    }

    @Override protected void onResume() {
        super.onResume();
        running = true;
        new Thread(this::loop).start();
        // الصوت فقط من داخل المنزل: حجمه الخام كبير على اتصال الإنترنت أو الريليه
        if (!Net.isRemote(this) && !Net.viaRelay(this)) { audioRunning = true; new Thread(this::audioLoop).start(); }
    }

    @Override protected void onPause() {
        super.onPause();
        running = false;
        audioRunning = false;
        AudioTrack t = track;
        if (t != null) { try { t.stop(); t.release(); } catch (Exception ignored) {} track = null; }
    }

    /** يقرأ صوت التلفاز الخام (PCM) من /audio ويشغّله مباشرة؛ يعيد المحاولة إن لم يكن البث متاحاً بعد. */
    private void audioLoop() {
        int minBuf = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        while (audioRunning) {
            HttpURLConnection c = null;
            try {
                c = Net.open(this, Net.base(this) + "audio");
                c.setReadTimeout(5000);
                if (c.getResponseCode() != 200) { Thread.sleep(2000); continue; }
                track = new AudioTrack(AudioManager.STREAM_MUSIC, 44100, AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, 8192) * 2, AudioTrack.MODE_STREAM);
                track.play();
                InputStream in = c.getInputStream();
                byte[] buf = new byte[4096];
                int n;
                while (audioRunning && (n = in.read(buf)) > 0) track.write(buf, 0, n);
            } catch (Exception ignored) {
            } finally {
                AudioTrack t = track; track = null;
                if (t != null) { try { t.stop(); t.release(); } catch (Exception ignore) {} }
                if (c != null) c.disconnect();
            }
            if (audioRunning) { try { Thread.sleep(1500); } catch (InterruptedException e) { return; } }
        }
    }

    private void loop() {
        boolean warned = false;
        int failures = 0;
        while (running) {
            HttpURLConnection c = null;
            try {
                boolean far = Net.isRemote(this);
                c = Net.open(this, Net.base(this) + "screenshot" + (far ? "?q=low" : ""));
                int code = c.getResponseCode();
                if (code == 401) { Net.askPin(this); running = false; break; }
                if (code == 403) {
                    runOnUiThread(() -> Ui.subtitle(this, "بانتظار موافقتك على التلفاز..."));
                    try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                    continue;
                }
                String type = c.getContentType();
                if (type != null && type.startsWith("image/")) {
                    final Bitmap bmp = BitmapFactory.decodeStream(c.getInputStream());
                    if (bmp != null) { last = bmp; runOnUiThread(() -> img.setImageBitmap(bmp)); }
                    failures = 0;
                    if (warned || shownFar != far) {
                        warned = false; shownFar = far;
                        runOnUiThread(() -> Ui.subtitle(this, far ? (Net.viaRelay(this) ? "مباشر عبر الإنترنت · مشفّر" : "مباشر من خارج المنزل · جودة موفّرة") : "مباشر · " + Net.active(this)));
                    }
                } else {
                    String body = Net.readAll(c.getInputStream()).trim();
                    if (!warned && "NO_ACCESS".equals(body)) {
                        warned = true;
                        runOnUiThread(() -> Ui.subtitle(this, "فعّل «خدمة التحكم» من إعدادات تطبيق التلفاز"));
                    } else if (!warned) {
                        warned = true;
                        runOnUiThread(() -> Ui.subtitle(this, "جاري تشغيل العرض..."));
                    }
                }
            } catch (Exception e) {
                if (++failures == 3) Net.toast(this, "تعذر الاتصال بالتلفاز");
            } finally {
                if (c != null) c.disconnect();
            }
            try { Thread.sleep(failures > 0 ? 1500 : warned ? 600 : Net.viaRelay(this) ? 50 : Net.isRemote(this) ? 250 : 60); } catch (InterruptedException e) { return; }
        }
    }
}
