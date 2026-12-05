package com.apptv.m92;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** يعرض ملفات تصنيف (فيديو/صور/موسيقى/مستندات) أو الملفات المستلمة، ويفتحها داخل التطبيق. */
public class LibraryActivity extends BaseActivity {
    public static final String RECEIVED = "received";
    private String mode;
    private LinearLayout list;
    private final ExecutorService thumbs = Executors.newFixedThreadPool(2);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = RECEIVED;
        list = findViewById(R.id.listContainer);
        if (RECEIVED.equals(mode)) {
            Ui.header(this, R.drawable.ic_inbox, "الملفات المستلمة", null);
            Media.markSeen(this);
        } else {
            Ui.header(this, Media.icon(mode), Media.label(mode), null);
        }
    }

    @Override protected void onResume() { super.onResume(); load(); }
    @Override protected void onDestroy() { super.onDestroy(); thumbs.shutdownNow(); }

    private void load() {
        list.removeAllViews();
        List<File> files = RECEIVED.equals(mode) ? Media.received(this) : Media.list(mode);
        Ui.subtitle(this, files.isEmpty() ? null
                : RECEIVED.equals(mode) ? files.size() + " ملف · تُحفظ تلقائياً كل ملف في مجلده"
                : files.size() + " ملف");
        Ui.empty(this, files.isEmpty()
                ? (RECEIVED.equals(mode) ? "لم تصل ملفات بعد\nأرسل ملفاً من Remote M92 وسيظهر هنا" : "لا توجد ملفات في " + Media.label(mode))
                : null);
        for (final File f : files) {
            String cat = Media.category(f.getName());
            String sub = Media.size(f.length()) + "  ·  "
                    + DateUtils.getRelativeTimeSpanString(f.lastModified(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                    + (RECEIVED.equals(mode) ? "  ·  " + Media.label(cat) : "");
            View r = Ui.row(this, list, Media.icon(cat), f.getName(), sub, null);
            r.setOnClickListener(v -> startActivity(new Intent(this, PlayerActivity.class).putExtra("path", f.getAbsolutePath())));
            r.setOnLongClickListener(v -> { confirmDelete(f); return true; });
            if (cat.equals(Media.PICTURES) || cat.equals(Media.VIDEOS)) thumb(f, cat, (ImageView) r.findViewById(R.id.rowIcon));
        }
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    private void confirmDelete(final File f) {
        new AlertDialog.Builder(this).setTitle(f.getName()).setMessage("حذف هذا الملف من التلفاز؟")
            .setPositiveButton("حذف", (d, w) -> { if (f.delete()) load(); })
            .setNegativeButton("إلغاء", null).show();
    }

    @SuppressWarnings("deprecation")
    private void thumb(final File f, final String cat, final ImageView iv) {
        thumbs.submit(() -> {
            Bitmap bmp = null;
            try {
                if (cat.equals(Media.VIDEOS)) {
                    bmp = ThumbnailUtils.createVideoThumbnail(f.getAbsolutePath(), MediaStore.Images.Thumbnails.MINI_KIND);
                } else {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                    o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / 160);
                    o.inJustDecodeBounds = false;
                    bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                }
            } catch (Throwable ignored) {}
            final Bitmap result = bmp;
            if (result != null) runOnUiThread(() -> { iv.setPadding(0, 0, 0, 0); iv.setClipToOutline(true); iv.setImageBitmap(result); });
        });
    }
}
