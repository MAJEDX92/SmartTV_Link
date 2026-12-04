package com.apptv.m92;
import android.app.*; import android.content.Context; import android.content.Intent; import android.graphics.Bitmap; import android.graphics.PixelFormat; import android.hardware.display.DisplayManager; import android.hardware.display.VirtualDisplay; import android.media.Image; import android.media.ImageReader; import android.media.projection.MediaProjection; import android.media.projection.MediaProjectionManager; import android.os.Build; import android.os.IBinder;
import java.io.ByteArrayOutputStream; import java.io.FileOutputStream; import java.nio.ByteBuffer;

public class ScreenCaptureService extends Service {
    public static byte[] latestFrame = null;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader imageReader;
    private int w = 1280, h = 720, dpi = 320;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getParcelableExtra("data") != null) {
            MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mgr.getMediaProjection(ActivityResult.RESULT_OK, intent.getParcelableExtra("data"));
            startCapture();
        }
        startForeground(3, createNotif());
        return START_STICKY;
    }

    private void startCapture() {
        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("TV_Mirror", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.getSurface(), null, null);
        imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            @Override public void onImageAvailable(ImageReader reader) {
                Image img = reader.acquireLatestImage();
                if (img != null) {
                    ByteBuffer buf = img.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buf.remaining()];
                    buf.get(bytes);
                    img.close();
                    latestFrame = compress(bytes);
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(new NotificationChannel("screen", "Screen", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "screen") : new Notification.Builder(this);
        return nb.setContentTitle("بث الشاشة يعمل").setSmallIcon(android.R.drawable.ic_menu_camera).build();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    // Helper class placeholder for RESULT_OK
    static class ActivityResult { static final int RESULT_OK = -1; }
}
