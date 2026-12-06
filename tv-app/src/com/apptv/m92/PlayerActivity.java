package com.apptv.m92;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.io.FileInputStream;
import java.util.List;
import java.util.Locale;

/**
 * عارض داخلي: فيديو، موسيقى، صور، PDF ونصوص — بدون مشغل خارجي.
 * أزرار الريموت: OK تشغيل/إيقاف، يمين/يسار تقديم وترجيع أو الملف/الصفحة التالية.
 */
public class PlayerActivity extends BaseActivity {
    private File file;
    private String cat;
    private List<File> siblings;
    private int index;

    private VideoView video;
    private ImageView image;
    private View bar, infoCard;
    private TextView barTitle, barSub;
    private final Handler handler = new Handler();

    private PdfRenderer pdf;
    private ParcelFileDescriptor pdfFd;
    private int page;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(R.layout.activity_player);
        video = findViewById(R.id.videoView);
        image = findViewById(R.id.imageView);
        bar = findViewById(R.id.bar);
        infoCard = findViewById(R.id.infoCard);
        barTitle = findViewById(R.id.barTitle);
        barSub = findViewById(R.id.barSub);

        String path = getIntent().getStringExtra("path");
        if (path == null) { finish(); return; }
        open(new File(path));
    }

    /** فتح ملف جديد من الجوال والمشغّل مفتوح */
    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        String path = intent.getStringExtra("path");
        if (path != null) open(new File(path));
    }

    private void open(File f) {
        closePdf();
        video.stopPlayback();
        for (int id : new int[]{R.id.videoView, R.id.imageView, R.id.textScroll, R.id.infoCard}) findViewById(id).setVisibility(View.GONE);
        file = f;
        cat = Media.category(f.getName());
        siblings = Media.list(cat);
        index = Math.max(0, siblings.indexOf(f));
        barTitle.setText(f.getName());

        if (!f.exists()) { info(R.drawable.ic_close, "الملف غير موجود", f.getName()); return; }
        if (cat.equals(Media.VIDEOS) || cat.equals(Media.MUSIC)) playMedia();
        else if (cat.equals(Media.PICTURES)) showImage();
        else if (Media.isPdf(f.getName())) openPdf();
        else if (Media.isText(f.getName())) showText();
        else openExternally(f);
    }

    /** أي نوع ملف آخر (APK، مستندات Office، أرشيف...): يُفتح بتطبيق خارجي مناسب على التلفاز. */
    private void openExternally(File f) {
        boolean apk = f.getName().toLowerCase(Locale.ROOT).endsWith(".apk");
        try {
            android.net.Uri uri = SimpleFileProvider.uriFor(f);
            String mime = apk ? "application/vnd.android.package-archive" : guessMime(f.getName());
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            if (apk && TvAccessibilityService.instance != null) TvAccessibilityService.instance.confirmInstallDialog();
            finish();
        } catch (Exception e) {
            info(R.drawable.ic_doc, f.getName(), apk ? "لا يوجد مثبّت حزم على هذا التلفاز"
                : "لا يوجد تطبيق على التلفاز يفتح هذا النوع · " + Media.size(f.length()));
        }
    }

    private static String guessMime(String name) {
        String ext = Media.ext(name);
        String type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return type != null ? type : "*/*";
    }

    // ---------------- فيديو وموسيقى ----------------
    private void playMedia() {
        video.setVisibility(View.VISIBLE);
        if (cat.equals(Media.MUSIC)) info(R.drawable.ic_music, file.getName(), "موسيقى");
        video.setVideoPath(file.getAbsolutePath());
        video.setOnPreparedListener(mp -> { video.start(); showBar(); });
        video.setOnCompletionListener(mp -> {
            if (index + 1 < siblings.size()) open(siblings.get(index + 1)); // التالي تلقائياً
            else showBar();
        });
        video.setOnErrorListener((mp, what, extra) -> {
            info(R.drawable.ic_close, "تعذر تشغيل الملف", "قد لا يدعم التلفاز هذه الصيغة");
            return true;
        });
    }

    private void togglePlay() {
        if (video.isPlaying()) video.pause(); else video.start();
        showBar();
    }

    private void seek(int seconds) {
        int pos = Math.max(0, Math.min(video.getDuration(), video.getCurrentPosition() + seconds * 1000));
        video.seekTo(pos);
        showBar();
    }

    private static String time(int ms) {
        int s = Math.max(0, ms / 1000);
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                         : String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    // ---------------- صور ----------------
    private void showImage() {
        image.setVisibility(View.VISIBLE);
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), o);
            int max = Math.max(o.outWidth, o.outHeight);
            o.inSampleSize = 1;
            while (max / o.inSampleSize > 2560) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            image.setImageBitmap(BitmapFactory.decodeFile(file.getAbsolutePath(), o));
        } catch (Throwable t) {
            info(R.drawable.ic_close, "تعذر عرض الصورة", file.getName());
        }
        showBar();
    }

    // ---------------- PDF ----------------
    private void openPdf() {
        try {
            pdfFd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            pdf = new PdfRenderer(pdfFd);
            page = 0;
            image.setVisibility(View.VISIBLE);
            renderPage();
        } catch (Exception e) {
            info(R.drawable.ic_close, "تعذر فتح ملف PDF", file.getName());
        }
    }

    private void renderPage() {
        PdfRenderer.Page p = pdf.openPage(page);
        int h = getResources().getDisplayMetrics().heightPixels * 2;
        int w = (int) ((float) p.getWidth() / p.getHeight() * h);
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.WHITE);
        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        p.close();
        image.setImageBitmap(bmp);
        showBar();
    }

    private void closePdf() {
        try { if (pdf != null) pdf.close(); if (pdfFd != null) pdfFd.close(); } catch (Exception ignored) {}
        pdf = null; pdfFd = null;
    }

    // ---------------- نصوص ----------------
    private void showText() {
        try {
            FileInputStream in = new FileInputStream(file);
            byte[] buf = new byte[(int) Math.min(file.length(), 512 * 1024)];
            int n = 0, r;
            while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
            in.close();
            ((TextView) findViewById(R.id.textView)).setText(new String(buf, 0, n, "UTF-8"));
            View scroll = findViewById(R.id.textScroll);
            scroll.setVisibility(View.VISIBLE);
            scroll.requestFocus();
            showBar();
        } catch (Exception e) {
            info(R.drawable.ic_close, "تعذر قراءة الملف", file.getName());
        }
    }

    // ---------------- واجهة ----------------
    private void info(int icon, String title, String sub) {
        ((ImageView) findViewById(R.id.infoIcon)).setImageResource(icon);
        ((TextView) findViewById(R.id.infoTitle)).setText(title);
        ((TextView) findViewById(R.id.infoSub)).setText(sub);
        infoCard.setVisibility(View.VISIBLE);
    }

    private final Runnable hideBar = () -> bar.animate().alpha(0f).setDuration(300);
    private final Runnable tick = new Runnable() { public void run() {
        if (video.getVisibility() == View.VISIBLE && bar.getAlpha() > 0) {
            updateSub();
            handler.postDelayed(this, 1000);
        }
    }};

    private void updateSub() {
        String counter = siblings.size() > 1 ? "   ·   " + (index + 1) + "/" + siblings.size() : "";
        if (video.getVisibility() == View.VISIBLE)
            barSub.setText((video.isPlaying() ? "▶  " : "❚❚  ") + time(video.getCurrentPosition()) + " / " + time(video.getDuration()) + counter);
        else if (pdf != null)
            barSub.setText("صفحة " + (page + 1) + " من " + pdf.getPageCount());
        else
            barSub.setText(Media.size(file.length()) + counter);
    }

    private void showBar() {
        updateSub();
        bar.animate().alpha(1f).setDuration(150);
        handler.removeCallbacks(hideBar);
        handler.removeCallbacks(tick);
        handler.postDelayed(hideBar, 3500);
        handler.postDelayed(tick, 1000);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        boolean media = video.getVisibility() == View.VISIBLE;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_SPACE:
                if (media) togglePlay(); else showBar();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (media) seek(10); else next(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (media) seek(-10); else next(-1);
                return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT: next(1); return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: next(-1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (findViewById(R.id.textScroll).getVisibility() != View.VISIBLE) { showBar(); return true; }
                break;
        }
        return super.onKeyDown(code, e);
    }

    /** الصفحة التالية في PDF أو الملف التالي في نفس المجلد */
    private void next(int dir) {
        if (pdf != null) {
            int np = page + dir;
            if (np >= 0 && np < pdf.getPageCount()) { page = np; renderPage(); } else showBar();
            return;
        }
        int ni = index + dir;
        if (ni >= 0 && ni < siblings.size()) open(siblings.get(ni)); else showBar();
    }

    @Override protected void onPause() { super.onPause(); if (video.isPlaying()) video.pause(); }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        video.stopPlayback();
        closePdf();
        super.onDestroy();
    }
}
