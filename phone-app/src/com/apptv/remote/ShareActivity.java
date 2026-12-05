package com.apptv.remote;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** يظهر في قائمة «مشاركة» بكل التطبيقات: الروابط تُفتح على التلفاز، النصوص تُكتب، والملفات تُرسل. */
public class ShareActivity extends Activity {
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { handle(getIntent()); } catch (Exception e) { Net.toast(this, "تعذر الإرسال"); }
        finish();
    }

    private void handle(Intent in) {
        if (Net.ip(this).isEmpty()) { Net.toast(this, "افتح Remote M92 واحفظ IP التلفاز أولاً"); return; }
        String action = in.getAction();
        if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> uris = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (uris != null) for (Uri u : uris) Uploader.upload(this, u);
            return;
        }
        if (!Intent.ACTION_SEND.equals(action)) return;
        Uri stream = in.getParcelableExtra(Intent.EXTRA_STREAM);
        if (stream != null) { Uploader.upload(this, stream); return; }
        String text = in.getStringExtra(Intent.EXTRA_TEXT);
        if (text == null || text.trim().isEmpty()) return;
        Matcher m = URL.matcher(text);
        if (m.find()) Net.fire(this, Net.base(this) + "open?url=" + Net.q(m.group()), "تم فتح الرابط على التلفاز");
        else Net.fire(this, Net.base(this) + "type?v=" + Net.q(text.trim()), "تم إرسال النص للتلفاز");
    }
}
