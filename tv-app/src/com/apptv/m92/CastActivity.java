package com.apptv.m92;

import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.VideoView;

import java.io.File;
import java.lang.ref.WeakReference;

/**
 * عرض مؤقت على التلفاز: صورة أو فيديو من الجوال، أو لوحة رسم/نص إذا لم تكن خدمة التحكم مفعّلة.
 * الملف المؤقت يُحذف عند الإغلاق ولا يدخل المكتبة.
 */
public class CastActivity extends BaseActivity {
    private static WeakReference<CastActivity> instance = new WeakReference<>(null);
    private File temp;
    private CastView board;

    public static void closeAll() {
        CastActivity a = instance.get();
        if (a != null) a.runOnUiThread(a::finish);
    }

    public static boolean isOpen() { return instance.get() != null; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        instance = new WeakReference<>(this);
        show(getIntent().getStringExtra("media"));
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        show(intent.getStringExtra("media"));
    }

    private void show(String media) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        if (temp != null && (media == null || !temp.getAbsolutePath().equals(media))) temp.delete();
        if (media != null) {
            temp = new File(media);
            if (Media.category(temp.getName()).equals(Media.PICTURES)) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(media, o);
                o.inSampleSize = 1;
                while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2560) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                iv.setImageBitmap(BitmapFactory.decodeFile(media, o));
                root.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            } else {
                VideoView vv = new VideoView(this);
                vv.setVideoPath(media);
                vv.setOnPreparedListener(mp -> { mp.setLooping(true); vv.start(); });
                root.addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            }
            if (CastView.current == board) CastView.current = null;
            board = null;
        } else {
            board = new CastView(this);
            board.setBoard(true);
            root.addView(board, new FrameLayout.LayoutParams(-1, -1));
            CastView.current = board;
        }
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setContentView(root);
    }

    @Override protected void onDestroy() {
        if (CastView.current == board) CastView.current = null;
        if (instance.get() == this) instance = new WeakReference<>(null);
        if (temp != null) temp.delete(); // عرض بدون حفظ
        super.onDestroy();
    }
}
