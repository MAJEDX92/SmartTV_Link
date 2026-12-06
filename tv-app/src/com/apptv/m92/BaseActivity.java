package com.apptv.m92;

import android.app.Activity;
import android.os.Bundle;

/** كل الشاشات ترث منها لتطبيق الثيم ولون الإطار وإعادة الرسم عند تغييرهما. */
public class BaseActivity extends Activity {
    private int stamp;

    @Override protected void onCreate(Bundle b) {
        stamp = Themes.stamp(this);
        setTheme(Themes.res(this));
        if (Themes.frame(this) > 0) getTheme().applyStyle(Themes.FRAMES[Themes.frame(this)], true);
        super.onCreate(b);
        AppBackground.apply(this);
    }

    @Override protected void onResume() {
        super.onResume();
        if (Themes.stamp(this) != stamp) recreate();
    }
}
