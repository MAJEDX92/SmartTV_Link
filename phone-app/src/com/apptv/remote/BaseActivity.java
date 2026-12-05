package com.apptv.remote;

import android.app.Activity;
import android.os.Bundle;

/** كل الشاشات ترث منها لتطبيق الثيم المختار وإعادة الرسم عند تغييره. */
public class BaseActivity extends Activity {
    private int themeAtCreate;

    @Override protected void onCreate(Bundle b) {
        themeAtCreate = Themes.index(this);
        setTheme(Themes.res(this));
        super.onCreate(b);
    }

    @Override protected void onResume() {
        super.onResume();
        if (Themes.index(this) != themeAtCreate) recreate();
    }
}
