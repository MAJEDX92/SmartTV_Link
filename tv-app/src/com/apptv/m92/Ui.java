package com.apptv.m92;

import android.app.Activity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** عناصر مشتركة لشاشات التلفاز. */
public final class Ui {
    private Ui() {}

    public static void header(final Activity a, int icon, String title, String sub) {
        ImageView i = a.findViewById(R.id.titleIcon);
        if (icon != 0) i.setImageResource(icon); else i.setVisibility(View.GONE);
        ((TextView) a.findViewById(R.id.titleText)).setText(title);
        subtitle(a, sub);
        a.findViewById(R.id.btnBack).setOnClickListener(v -> a.finish());
    }

    /** زر إجراء في رأس الشاشة (مثل "إضافة ملف") */
    public static void action(Activity a, int icon, View.OnClickListener l) {
        android.widget.ImageButton b = a.findViewById(R.id.btnAction);
        b.setImageResource(icon);
        b.setVisibility(View.VISIBLE);
        b.setOnClickListener(l);
    }

    public static void subtitle(Activity a, String sub) {
        TextView s = a.findViewById(R.id.subtitleText);
        s.setText(sub == null ? "" : sub);
        s.setVisibility(sub == null || sub.isEmpty() ? View.GONE : View.VISIBLE);
    }

    public static View row(Activity a, LinearLayout parent, int icon, String title, String sub, String value) {
        View v = a.getLayoutInflater().inflate(R.layout.item_row, parent, false);
        ((ImageView) v.findViewById(R.id.rowIcon)).setImageResource(icon);
        ((TextView) v.findViewById(R.id.rowTitle)).setText(title);
        TextView s = v.findViewById(R.id.rowSub);
        if (sub != null && !sub.isEmpty()) { s.setText(sub); s.setVisibility(View.VISIBLE); }
        ((TextView) v.findViewById(R.id.rowValue)).setText(value == null ? "" : value);
        parent.addView(v);
        return v;
    }

    public static void section(Activity a, LinearLayout parent, String title) {
        TextView t = (TextView) a.getLayoutInflater().inflate(R.layout.item_section, parent, false);
        t.setText(title);
        parent.addView(t);
    }

    public static void empty(Activity a, String msg) {
        TextView e = a.findViewById(R.id.emptyText);
        e.setText(msg == null ? "" : msg);
        e.setVisibility(msg == null ? View.GONE : View.VISIBLE);
        a.findViewById(R.id.listScroll).setVisibility(msg == null ? View.VISIBLE : View.GONE);
    }
}
