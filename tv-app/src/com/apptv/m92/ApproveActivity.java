package com.apptv.m92;

import android.os.Bundle;
import android.widget.TextView;

/** «جهاز جديد يطلب التحكم بالتلفاز» — سماح أو رفض بالريموت. */
public class ApproveActivity extends BaseActivity {
    private String id, name;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_approve);
        bind();
        findViewById(R.id.btnAllow).setOnClickListener(v -> {
            Devices.approve(this, id, name);
            TvAccessibilityService acc = TvAccessibilityService.instance;
            if (acc != null) acc.showToast("تمت الموافقة", name + " يستطيع التحكم الآن", R.drawable.ic_check);
            finish();
        });
        findViewById(R.id.btnDeny).setOnClickListener(v -> { Devices.deny(id); finish(); });
        findViewById(R.id.btnDeny).requestFocus(); // الرفض هو الاختيار الافتراضي للأمان
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        bind();
    }

    private void bind() {
        id = getIntent().getStringExtra("id");
        name = getIntent().getStringExtra("name");
        if (name == null || name.isEmpty()) name = "جهاز غير معروف";
        ((TextView) findViewById(R.id.deviceName)).setText(name);
    }

    @Override public void onBackPressed() { Devices.deny(id); super.onBackPressed(); }
}
