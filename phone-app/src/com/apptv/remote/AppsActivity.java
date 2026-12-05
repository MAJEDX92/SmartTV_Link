package com.apptv.remote;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** قائمة تطبيقات التلفاز: اضغط على أي تطبيق لفتحه. */
public class AppsActivity extends BaseActivity {
    private LinearLayout list;
    private final ExecutorService icons = Executors.newFixedThreadPool(4);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.header(this, "تطبيقات التلفاز", "جاري التحميل...");
        Ui.action(this, R.drawable.ic_refresh, v -> load());
        list = findViewById(R.id.listContainer);
        load();
    }

    @Override protected void onDestroy() { super.onDestroy(); icons.shutdownNow(); }

    private void load() {
        Net.get(this, Net.base(this) + "apps", this::render);
    }

    private void render(String body) {
        list.removeAllViews();
        int count = 0;
        for (String line : body.split("\n")) {
            int bar = line.indexOf('|');
            if (bar <= 0) continue;
            final String pkg = line.substring(0, bar), label = line.substring(bar + 1);
            View r = Ui.row(this, list, R.drawable.ic_apps, label, pkg, null);
            r.setOnClickListener(v -> {
                Ui.haptic(v);
                Net.get(this, Net.base(this) + "launch?pkg=" + Net.q(pkg), res -> Net.toast(this, "تم فتح " + label));
            });
            loadIcon(pkg, (ImageView) r.findViewById(R.id.rowIcon));
            count++;
        }
        Ui.subtitle(this, count + " تطبيق");
        Ui.empty(this, count == 0 ? "لا توجد تطبيقات" : null);
    }

    private void loadIcon(final String pkg, final ImageView iv) {
        icons.submit(() -> {
            HttpURLConnection c = null;
            try {
                c = Net.open(this, Net.base(this) + "icon?pkg=" + Net.q(pkg));
                if (c.getResponseCode() != 200) return;
                byte[] data = Net.readBytes(c.getInputStream());
                final Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bmp != null) runOnUiThread(() -> { iv.setPadding(4, 4, 4, 4); iv.setImageBitmap(bmp); });
            } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
        });
    }
}
