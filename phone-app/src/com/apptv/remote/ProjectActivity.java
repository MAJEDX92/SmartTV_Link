package com.apptv.remote;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

/** العرض على شاشة التلفاز بدون حفظ: نص، رسم، صورة، فيديو. */
public class ProjectActivity extends BaseActivity {
    private static final int PICK_IMAGE = 1, PICK_VIDEO = 2;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_list);
        Ui.header(this, "العرض على التلفاز", "يظهر على الشاشة مباشرة ولا يُحفظ");
        LinearLayout list = findViewById(R.id.listContainer);

        Ui.row(this, list, R.drawable.ic_text, "كتابة على الشاشة", "نص كبير يظهر فوق ما تشاهده", null).setOnClickListener(v -> askText());
        Ui.row(this, list, R.drawable.ic_brush, "الرسم على الشاشة", "ارسم بإصبعك ويظهر على التلفاز مباشرة", null)
            .setOnClickListener(v -> startActivity(new Intent(this, DrawActivity.class)));
        Ui.row(this, list, R.drawable.ic_image, "عرض صورة", "تُعرض بملء الشاشة ثم تُحذف عند الإغلاق", null).setOnClickListener(v -> pick("image/*", PICK_IMAGE));
        Ui.row(this, list, R.drawable.ic_video, "عرض فيديو", "يعمل بتكرار حتى تغلقه", null).setOnClickListener(v -> pick("video/*", PICK_VIDEO));
        Ui.row(this, list, R.drawable.ic_close, "إيقاف العرض", "يزيل النص والرسم والصورة من التلفاز", null)
            .setOnClickListener(v -> Net.get(this, Net.base(this) + "cast/close", body -> Net.toast(this, "تم إيقاف العرض")));
    }

    private void askText() {
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        in.setMinLines(2);
        in.setHint("مثال: العشاء جاهز 🍽");
        new AlertDialog.Builder(this).setTitle("كتابة على شاشة التلفاز").setView(in)
            .setPositiveButton("عرض كبير", (d, w) -> sendText(in.getText().toString(), 64))
            .setNeutralButton("عرض متوسط", (d, w) -> sendText(in.getText().toString(), 40))
            .setNegativeButton("إلغاء", null).show();
    }

    private void sendText(String t, int size) {
        if (t.trim().isEmpty()) return;
        Net.get(this, Net.base(this) + "cast/text?size=" + size + "&v=" + Net.q(t.trim()), body -> Net.toast(this, "يظهر الآن على التلفاز"));
    }

    private void pick(String type, int req) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType(type);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "اختر"), req);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res == RESULT_OK && data != null && data.getData() != null) Uploader.cast(this, data.getData());
    }
}
