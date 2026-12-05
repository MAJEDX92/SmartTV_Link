package com.apptv.remote;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import java.net.URLEncoder;

public class TypeActivity extends Activity {
    private String ip;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_type);
        ip = getIntent().getStringExtra("ip");
        final EditText input = findViewById(R.id.typeInput);
        findViewById(R.id.btnSendText).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            final String text = input.getText().toString();
            if (text.isEmpty()) return;
            try {
                Net.get(TypeActivity.this, "http://" + ip + ":8080/type?v=" + URLEncoder.encode(text, "UTF-8"), new Net.Result() {
                    public void done(String body) {
                        if ("NO_FIELD".equals(body.trim()))
                            Toast.makeText(TypeActivity.this, "لا يوجد حقل نص محدد على التلفاز", Toast.LENGTH_SHORT).show();
                        else { Toast.makeText(TypeActivity.this, "تم الإرسال", Toast.LENGTH_SHORT).show(); input.setText(""); }
                    }
                });
            } catch (Exception e) {}
        }});
    }
}
