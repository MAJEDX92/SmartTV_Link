package com.apptv.m92;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.IBinder;
import android.os.Parcelable;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

public class ScreenCaptureService extends Service {
    public static volatile byte[] latestFrame = null;
    public static volatile boolean active = false;
    /** متاح لـ /audio في ServerService: يقرأ منه مباشرة عينات PCM خام (16-bit، 44100Hz، قناتان). */
    public static volatile AudioRecord mic = null;
    public static final int AUDIO_RATE = 44100;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader imageReader;
    private int w = 1280, h = 720, dpi = 320;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // يجب أن تبدأ الخدمة في الواجهة قبل طلب MediaProjection (Android 10+)
        Notification n = createNotif();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(3, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(3, n);
        try {
            if (intent != null && projection == null) {
                Parcelable data = intent.getParcelableExtra("data");
                if (data != null) {
                    MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                    projection = mgr.getMediaProjection(android.app.Activity.RESULT_OK, (Intent) data);
                    if (projection != null) { startCapture(); startAudio(); active = true; }
                }
            }
        } catch (Exception e) { android.util.Log.e("TV_M92", "capture start failed", e); }
        return START_NOT_STICKY;
    }

    private void startCapture() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        dpi = dm.densityDpi;
        // تصغير الدقة لتخفيف الحمل مع الحفاظ على نسبة الشاشة
        float scale = 1280f / Math.max(dm.widthPixels, dm.heightPixels);
        if (scale > 1f) scale = 1f;
        w = Math.max(2, (int) (dm.widthPixels * scale));
        h = Math.max(2, (int) (dm.heightPixels * scale));
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                if (display != null) display.release();
                if (imageReader != null) imageReader.close();
                stopAudio();
                latestFrame = null;
                active = false;
                stopSelf();
            }
        }, null);
        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        display = projection.createVirtualDisplay("TV_Mirror", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.getSurface(), null, null);
        imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            private long last = 0;
            @Override
            public void onImageAvailable(ImageReader reader) {
                Image img = null;
                try {
                    img = reader.acquireLatestImage();
                    if (img == null) return;
                    long now = System.currentTimeMillis();
                    if (now - last < 80) return; // حتى 12 صورة في الثانية
                    last = now;
                    latestFrame = toJpeg(img);
                } catch (Exception e) {
                } finally {
                    if (img != null) img.close();
                }
            }
        }, null);
    }

    /**
     * يلتقط صوت تشغيل التلفاز (لا المايك) عبر نفس تصريح البث. يحتاج صلاحية RECORD_AUDIO وAndroid 10+،
     * وبعض التطبيقات تمنع التقاط صوتها (محتوى محمي بحقوق DRM)، فلا يظهر صوتها حتى لو نجح الالتقاط.
     */
    private void startAudio() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
        try {
            AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build();
            AudioFormat fmt = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(AUDIO_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build();
            int minBuf = AudioRecord.getMinBufferSize(AUDIO_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord r = new AudioRecord.Builder()
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(Math.max(minBuf, 4096) * 4)
                .setAudioPlaybackCaptureConfig(cfg)
                .build();
            r.startRecording();
            mic = r;
        } catch (Exception e) { android.util.Log.w("TV_M92", "audio capture failed", e); mic = null; }
    }

    private void stopAudio() {
        AudioRecord r = mic;
        mic = null;
        if (r != null) { try { r.stop(); r.release(); } catch (Exception ignored) {} }
    }

    // يراعي rowStride حتى لا تظهر الصورة مشوهة
    private byte[] toJpeg(Image img) {
        Image.Plane plane = img.getPlanes()[0];
        ByteBuffer buf = plane.getBuffer();
        int pixelStride = plane.getPixelStride();
        int rowPadding = plane.getRowStride() - pixelStride * w;
        Bitmap full = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888);
        full.copyPixelsFromBuffer(buf);
        Bitmap bmp = rowPadding == 0 ? full : Bitmap.createBitmap(full, 0, 0, w, h);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 42, baos);
        if (bmp != full) bmp.recycle();
        full.recycle();
        return baos.toByteArray();
    }

    @Override
    public void onDestroy() {
        active = false;
        latestFrame = null;
        stopAudio();
        if (projection != null) { try { projection.stop(); } catch (Exception ignored) {} projection = null; }
        super.onDestroy();
    }

    private Notification createNotif() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel("screen", "Screen", NotificationManager.IMPORTANCE_LOW));
        }
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nb = new Notification.Builder(this, "screen");
        else nb = new Notification.Builder(this);
        return nb.setContentTitle("بث الشاشة يعمل").setSmallIcon(R.drawable.stat_screen).build();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
