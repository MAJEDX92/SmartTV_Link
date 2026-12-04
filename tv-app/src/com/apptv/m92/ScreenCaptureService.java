package com.apptv.m92;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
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
    public static byte[] latestFrame = null;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader imageReader;
    private int w = 1280, h = 720, dpi = 320;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (intent != null) {
                Parcelable data = intent.getParcelableExtra("data");
                if (data != null) {
                    MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                    projection = mgr.getMediaProjection(-1, (Intent) data);
                    startCapture();
                }
            }
        } catch (Exception e) { }
        startForeground(3, createNotif());
        return START_STICKY;
    }

    private void startCapture() {
        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("TV_Mirror", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.getSurface(), null, null);
        imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            @Override
            public void onImageAvailable(ImageReader reader) {
                Image img = reader.acquireLatestImage();
                if (img != null) {
                    try {
                        ByteBuffer buf = img.getPlanes()[0].getBuffer();
                        byte[] bytes = new byte[buf.remaining()];
                        buf.get(bytes);
                        img.close();
                        latestFrame = compress(bytes);
                    } catch (Exception e) { }
                }
            }
        }, null);
    }

    private byte[] compress(byte[] raw) {
        try {
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            ByteBuffer buf = ByteBuffer.wrap(raw);
            bmp.copyPixelsFromBuffer(buf);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 40, baos);
            return baos.toByteArray();
        } catch (Exception e) { return raw; }
    }

    private Notification createNotif() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel("screen", "Screen", NotificationManager.IMPORTANCE_LOW));
        }
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nb = new Notification.Builder(this, "screen");
        else nb = new Notification.Builder(this);
        return nb.setContentTitle("بث الشاشة يعمل").setSmallIcon(android.R.drawable.ic_menu_camera).build();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}
