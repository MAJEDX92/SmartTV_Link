package com.apptv.remote;

import android.app.Activity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** عناصر واجهة مشتركة: رأس الصفحة وصفوف القوائم الزجاجية. */
public final class Ui {
    private Ui() {}

    public static void header(final Activity a, String title, String sub) {
        ((TextView) a.findViewById(R.id.titleText)).setText(title);
        subtitle(a, sub);
        a.findViewById(R.id.btnBack).setOnClickListener(v -> a.onBackPressed());
    }

    public static void subtitle(Activity a, String sub) {
        TextView s = a.findViewById(R.id.subtitleText);
        s.setText(sub == null ? "" : sub);
        s.setVisibility(sub == null || sub.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** زر إضافي في الرأس (مثل التحديث) */
    public static void action(Activity a, int icon, View.OnClickListener l) {
        ImageButton b = a.findViewById(R.id.btnAction);
        b.setImageResource(icon);
        b.setVisibility(View.VISIBLE);
        b.setOnClickListener(l);
    }

    /** زر ثانٍ إضافي في الرأس (بجانب الأول)، مثل إرسال تطبيق للتلفاز */
    public static void action2(Activity a, int icon, View.OnClickListener l) {
        ImageButton b = a.findViewById(R.id.btnAction2);
        b.setImageResource(icon);
        b.setVisibility(View.VISIBLE);
        b.setOnClickListener(l);
    }

    public static View row(Activity a, LinearLayout parent, int icon, String title, String sub, String badge) {
        View v = a.getLayoutInflater().inflate(R.layout.item_row, parent, false);
        ((ImageView) v.findViewById(R.id.rowIcon)).setImageResource(icon);
        ((TextView) v.findViewById(R.id.rowTitle)).setText(title);
        TextView s = v.findViewById(R.id.rowSub);
        if (sub != null && !sub.isEmpty()) { s.setText(sub); s.setVisibility(View.VISIBLE); }
        ((TextView) v.findViewById(R.id.rowBadge)).setText(badge == null ? "" : badge);
        parent.addView(v);
        return v;
    }

    /** يُظهر رسالة بدل القائمة عندما تكون فارغة (msg = null لإخفائها) */
    public static void empty(Activity a, String msg) {
        TextView e = a.findViewById(R.id.emptyText);
        View list = (View) a.findViewById(R.id.listContainer).getParent();
        e.setText(msg == null ? "" : msg);
        e.setVisibility(msg == null ? View.GONE : View.VISIBLE);
        list.setVisibility(msg == null ? View.VISIBLE : View.GONE);
    }

    public static void haptic(View v) {
        if (Net.prefs(v.getContext()).getBoolean("vibrate", true))
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
}
