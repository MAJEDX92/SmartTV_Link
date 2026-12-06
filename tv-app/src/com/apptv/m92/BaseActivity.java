package com.apptv.m92;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** كل الشاشات ترث منها لتطبيق الثيم ولون الإطار، إعادة الرسم عند تغييرهما، وانتقال سلس بين الشاشات. */
public class BaseActivity extends Activity {
    private int stamp;

    @Override protected void onCreate(Bundle b) {
        stamp = Themes.stamp(this);
        setTheme(Themes.res(this));
        if (Themes.frame(this) > 0) getTheme().applyStyle(Themes.FRAMES[Themes.frame(this)], true);
        if (Themes.cardStyle(this) > 0) getTheme().applyStyle(Themes.CARD_STYLES[Themes.cardStyle(this)], true);
        super.onCreate(b);
        AppBackground.apply(this);
    }

    @Override protected void onResume() {
        super.onResume();
        if (Themes.stamp(this) != stamp) recreate();
    }

    /** انتقال سلس (تلاشٍ) عند فتح أي شاشة، بدل القفزة الفجائية الافتراضية */
    @Override public void startActivity(Intent i) {
        super.startActivity(i);
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
    }
}
