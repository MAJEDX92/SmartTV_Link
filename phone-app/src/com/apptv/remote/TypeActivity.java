package com.apptv.remote;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.Switch;

public class TypeActivity extends BaseActivity {
    private EditText input;
    private Switch live;
    private final Handler handler = new Handler();
    private final Runnable liveSend = () -> push(false);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_type);
        Ui.header(this, "الكتابة على التلفاز", null);
        input = findViewById(R.id.typeInput);
        live = findViewById(R.id.swLive);
        live.setChecked(Net.prefs(this).getBoolean("live_type", false));
        live.setOnCheckedChangeListener((v, on) -> Net.prefs(this).edit().putBoolean("live_type", on).apply());

        findViewById(R.id.btnSendText).setOnClickListener(v -> push(true));
        findViewById(R.id.btnYt).setOnClickListener(v -> Net.youtube(this, input.getText().toString()));
        findViewById(R.id.btnMic).setOnClickListener(v -> {
            try {
                Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-SA");
                startActivityForResult(i, 1);
            } catch (Exception e) { Net.toast(this, "الكتابة بالصوت غير متاحة في جوالك"); }
        });
        findViewById(R.id.btnPaste).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = cm != null ? cm.getPrimaryClip() : null;
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence cs = clip.getItemAt(0).coerceToText(this);
                if (cs != null) { input.setText(cs); input.setSelection(input.length()); }
            }
        });

        // الوضع المباشر: يرسل النص بعد توقفك عن الكتابة بلحظة
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                if (!live.isChecked()) return;
                handler.removeCallbacks(liveSend);
                handler.postDelayed(liveSend, 350);
            }
        });
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        java.util.ArrayList<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (r == null || r.isEmpty()) return;
        input.append((input.length() > 0 ? " " : "") + r.get(0));
        input.setSelection(input.length());
        if (!live.isChecked()) push(true);
    }

    private void push(final boolean clear) {
        final String text = input.getText().toString();
        if (text.isEmpty() && clear) return;
        Net.get(this, Net.base(this) + "type?v=" + Net.q(text), body -> {
            if ("NO_FIELD".equals(body.trim())) Net.toast(this, "حدد حقل كتابة على التلفاز أولاً");
            else if (clear) { Net.toast(this, "تم الإرسال"); if (!live.isChecked()) input.setText(""); }
        });
    }
}
