package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** تطبيقات التلفاز في شبكة أيقونات: اضغط لفتح التطبيق، واضغط مطوّلاً لحذفه. */
public class AppsActivity extends BaseActivity {
    private static final int REQ_APK = 92;
    private LinearLayout list;
    private GridLayout grid;
    private final ExecutorService icons = Executors.newFixedThreadPool(4);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.header(this, "تطبيقات التلفاز", "جاري التحميل...");
        Ui.action(this, R.drawable.ic_refresh, v -> load());
        Ui.action2(this, R.drawable.ic_send, v -> pickApk());
        list = findViewById(R.id.listContainer);
        load();
    }

    private void pickApk() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("application/vnd.android.package-archive");
        try {
            startActivityForResult(Intent.createChooser(i, "اختر تطبيق (APK) لإرساله للتلفاز"), REQ_APK);
        } catch (Exception e) {
            Net.toast(this, "لا يوجد تطبيق لاختيار الملفات");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_APK && res == RESULT_OK && data != null && data.getData() != null) {
            Uploader.upload(this, data.getData());
            Net.toast(this, "سيتم تثبيته تلقائياً على التلفاز فور وصوله");
            new android.os.Handler(getMainLooper()).postDelayed(this::load, 18_000);
        }
    }

    @Override protected void onDestroy() { super.onDestroy(); icons.shutdownNow(); }

    private void load() {
        Net.get(this, Net.base(this) + "apps", this::render);
    }

    private void render(String body) {
        list.removeAllViews();
        grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        list.addView(grid);
        int count = 0;
        for (String line : body.split("\n")) {
            int bar = line.indexOf('|');
            if (bar <= 0) continue;
            final String pkg = line.substring(0, bar), label = line.substring(bar + 1);
            addTile(pkg, label);
            count++;
        }
        Ui.subtitle(this, count + " تطبيق");
        Ui.empty(this, count == 0 ? "لا توجد تطبيقات" : null);
    }

    private void addTile(final String pkg, final String label) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding((int) (8 * d), (int) (12 * d), (int) (8 * d), (int) (10 * d));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = 0;
        lp.height = GridLayout.LayoutParams.WRAP_CONTENT;
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.setMargins((int) (4 * d), (int) (4 * d), (int) (4 * d), (int) (4 * d));
        tile.setLayoutParams(lp);
        tile.setBackgroundResource(R.drawable.bg_glass_btn);
        tile.setClickable(true);
        tile.setFocusable(true);

        ImageView icon = new ImageView(this);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d));
        icon.setLayoutParams(ilp);
        icon.setImageResource(R.drawable.ic_apps);
        tile.addView(icon);

        TextView name = new TextView(this);
        name.setText(label);
        name.setTextColor(0xFFE4E4E7);
        name.setTextSize(11);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = (int) (6 * d);
        name.setLayoutParams(nlp);
        tile.addView(name);

        tile.setOnClickListener(v -> {
            Ui.haptic(v);
            Net.get(this, Net.base(this) + "launch?pkg=" + Net.q(pkg), res -> Net.toast(this, "تم فتح " + label));
        });
        tile.setOnLongClickListener(v -> { confirmDelete(pkg, label); return true; });

        grid.addView(tile);
        loadIcon(pkg, icon);
    }

    private void confirmDelete(String pkg, String label) {
        new AlertDialog.Builder(this).setMessage("حذف «" + label + "» من التلفاز؟")
            .setPositiveButton("حذف", (d, w) -> Net.get(this, Net.base(this) + "appdelete?pkg=" + Net.q(pkg), body -> {
                Net.toast(this, "OK".equals(body.trim()) ? "تم إرسال أمر الحذف" : "تعذر الحذف");
                load();
            }))
            .setNegativeButton("إلغاء", null).show();
    }

    private void loadIcon(final String pkg, final ImageView iv) {
        icons.submit(() -> {
            HttpURLConnection c = null;
            try {
                c = Net.open(this, Net.base(this) + "icon?pkg=" + Net.q(pkg));
                if (c.getResponseCode() != 200) return;
                byte[] data = Net.readBytes(c.getInputStream());
                final Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bmp != null) runOnUiThread(() -> iv.setImageBitmap(bmp));
            } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
        });
    }
}
