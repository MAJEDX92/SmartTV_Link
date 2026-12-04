package com.apptv.remote;
import android.app.Activity; import android.content.Context; import android.content.SharedPreferences; import android.os.Bundle; import android.view.View; import android.widget.ArrayAdapter; import android.widget.Button; import android.widget.ListView; import android.widget.Toast;
import java.util.ArrayList;
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private ArrayAdapter<String> adapter;
    private ArrayList<String> clipboardItems;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setContentView(R.layout.activity_settings);
        prefs = getSharedPreferences("Settings", Context.MODE_PRIVATE);
        findViewById(R.id.themeBlue).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("theme", "blue").apply();
            Toast.makeText(SettingsActivity.this, "تم اختيار الثيم الأزرق", Toast.LENGTH_SHORT).show();
        }});
        findViewById(R.id.themeDark).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("theme", "dark").apply();
            Toast.makeText(SettingsActivity.this, "تم اختيار الثيم الداكن", Toast.LENGTH_SHORT).show();
        }});
        findViewById(R.id.themeLight).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("theme", "light").apply();
            Toast.makeText(SettingsActivity.this, "تم اختيار الثيم الفاتح", Toast.LENGTH_SHORT).show();
        }});
        ListView list = findViewById(R.id.clipboardList);
        clipboardItems = new ArrayList<>();
        clipboardItems.add("نص تجريبي 1 (اضغط لدبوسه)");
        clipboardItems.add("نص تجريبي 2 (ينتهي بعد يومين)");
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, clipboardItems);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() { public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
            Toast.makeText(SettingsActivity.this, "تم تثبيت النص بالدبوس", Toast.LENGTH_SHORT).show();
        }});
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
    }
}
