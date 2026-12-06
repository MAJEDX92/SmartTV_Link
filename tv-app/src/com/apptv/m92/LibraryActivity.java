package com.apptv.m92;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** يعرض ملفات تصنيف (فيديو/صور/موسيقى/مستندات) أو الملفات المستلمة، ويفتحها داخل التطبيق. */
public class LibraryActivity extends BaseActivity {
    public static final String RECEIVED = "received";
    private static final int REQ_IMPORT = 71;
    private String mode;
    private LinearLayout list;
    private final ExecutorService thumbs = Executors.newFixedThreadPool(2);
    private final ExecutorService io = Executors.newSingleThreadExecutor();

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
        // استيراد ملفات من مدير الملفات مباشرة إلى هذا المجلد (ما عدا شاشة المستلمة والتطبيقات)
        if (!RECEIVED.equals(mode) && !Media.APPS.equals(mode)) {
            Ui.action(this, R.drawable.ic_add, v -> pickToImport());
        }
    }

    private void pickToImport() {
        String type = Media.PICTURES.equals(mode) ? "image/*"
                : Media.VIDEOS.equals(mode) ? "video/*"
                : Media.MUSIC.equals(mode) ? "audio/*" : "*/*";
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType(type);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "اختر ملفات لإضافتها"), REQ_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "لا يوجد مدير ملفات على التلفاز", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMPORT || res != RESULT_OK || data == null) return;
        final java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
        if (data.getClipData() != null) {
            for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        Toast.makeText(this, "جاري إضافة " + uris.size() + " ملف...", Toast.LENGTH_SHORT).show();
        io.submit(() -> {
            int ok = 0;
            for (Uri u : uris) if (importOne(u)) ok++;
            final int done = ok;
            runOnUiThread(() -> { Toast.makeText(this, "أُضيف " + done + " ملف", Toast.LENGTH_SHORT).show(); load(); });
        });
    }

    /** ينسخ ملفاً من مدير الملفات إلى مجلد التصنيف الحالي */
    private boolean importOne(Uri uri) {
        InputStream is = null;
        FileOutputStream fos = null;
        try {
            String name = queryName(uri);
            File d = Media.folder(mode);
            if (!d.exists()) d.mkdirs();
            File out = new File(d, name);
            for (int n = 2; out.exists(); n++) {
                int dot = name.lastIndexOf('.');
                String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
                out = new File(d, base + " (" + n + ")" + ext);
            }
            is = getContentResolver().openInputStream(uri);
            if (is == null) return false;
            fos = new FileOutputStream(out);
            byte[] buf = new byte[64 * 1024]; int r;
            while ((r = is.read(buf)) != -1) fos.write(buf, 0, r);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (is != null) is.close(); } catch (Exception ignored) {}
            try { if (fos != null) fos.close(); } catch (Exception ignored) {}
        }
    }

    private String queryName(Uri uri) {
        String name = "ملف_" + System.currentTimeMillis();
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && c.getString(i) != null) name = c.getString(i);
            }
        } catch (Exception ignored) {}
        return name;
    }

    @Override protected void onResume() { super.onResume(); load(); }
    @Override protected void onDestroy() { super.onDestroy(); thumbs.shutdownNow(); io.shutdownNow(); }

    private void load() {
        if (Media.APPS.equals(mode)) { loadApps(); return; }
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

    /** مجلد التطبيقات: يعرض التطبيقات المثبتة على التلفاز (تُشغَّل بالنقر) ثم ملفات APK المرسلة (تُثبَّت بالنقر) */
    private void loadApps() {
        list.removeAllViews();
        android.content.pm.PackageManager pm = getPackageManager();

        // أولاً: التطبيقات المثبتة القابلة للتشغيل - واجهة التلفاز ثم الهاتف
        java.util.LinkedHashMap<String, android.content.pm.ResolveInfo> apps = new java.util.LinkedHashMap<>();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(leanback, 0)) apps.put(ri.activityInfo.packageName, ri);
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            if (!apps.containsKey(ri.activityInfo.packageName)) apps.put(ri.activityInfo.packageName, ri);
        }
        apps.remove(getPackageName()); // لا نعرض أنفسنا

        List<File> apks = Media.list(Media.APPS);
        Ui.subtitle(this, apps.size() + " تطبيق مثبّت" + (apks.isEmpty() ? "" : "  ·  " + apks.size() + " APK مرسل"));
        Ui.empty(this, apps.isEmpty() && apks.isEmpty() ? "لا توجد تطبيقات\nأرسل APK من Remote M92 لتثبيته هنا" : null);

        if (!apps.isEmpty()) {
            Ui.section(this, list, "تطبيقات التلفاز");
            for (android.content.pm.ResolveInfo ri : apps.values()) {
                final String pkg = ri.activityInfo.packageName;
                final String label = String.valueOf(ri.loadLabel(pm));
                View r = Ui.row(this, list, R.drawable.ic_apps, label, pkg, null);
                try { ((ImageView) r.findViewById(R.id.rowIcon)).setImageDrawable(ri.loadIcon(pm)); } catch (Throwable ignored) {}
                r.setOnClickListener(v -> {
                    Intent li = pm.getLaunchIntentForPackage(pkg);
                    if (li == null) li = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(pkg);
                    try { li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(li); }
                    catch (Exception e) { Toast.makeText(this, "تعذّر فتح " + label, Toast.LENGTH_SHORT).show(); }
                });
            }
        }

        if (!apks.isEmpty()) {
            Ui.section(this, list, "تطبيقات مرسلة (اضغط للتثبيت)");
            for (final File f : apks) {
                View r = Ui.row(this, list, R.drawable.ic_apps, f.getName(), Media.size(f.length()), null);
                r.setOnClickListener(v -> { AppInstaller.install(this, f); Toast.makeText(this, "جاري التثبيت...", Toast.LENGTH_SHORT).show(); });
                r.setOnLongClickListener(v -> { confirmDelete(f); return true; });
            }
        }
        if (list.getChildCount() > 0) {
            for (int k = 0; k < list.getChildCount(); k++) {
                if (list.getChildAt(k).isFocusable()) { list.getChildAt(k).requestFocus(); break; }
            }
        }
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
