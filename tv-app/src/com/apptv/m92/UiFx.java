package com.apptv.m92;

import android.view.View;

/** لمسات بصرية خفيفة ومشتركة بين الشاشات: تكبير طفيف وسلس للبطاقة عند التركيز عليها بالريموت. */
final class UiFx {
    private UiFx() {}

    static void focusScale(View v) {
        v.setOnFocusChangeListener((view, focused) ->
            view.animate().scaleX(focused ? 1.06f : 1f).scaleY(focused ? 1.06f : 1f).setDuration(140).start());
    }
}
