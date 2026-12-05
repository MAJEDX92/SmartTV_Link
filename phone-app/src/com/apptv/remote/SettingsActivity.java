package com.apptv.remote;
import android.app.Activity; import android.content.Context; import android.content.SharedPreferences; import android.os.Bundle; import android.view.View; import android.widget.ArrayAdapter; import android.widget.Button; import android.widget.ListView; import android.widget.Toast;
import java.util.ArrayList; import java.util.Map;

public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private ArrayAdapter<String> adapter;
    private ArrayList<String> displayItems;
    private ArrayList<String> keys;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setContentView(R.layout.activity_settings);
        prefs = getSharedPreferences("Settings", Context.MODE_PRIVATE);
        
        findViewById(R.id.themeBlue).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("theme", "blue").apply(); Toast.makeText(SettingsActivity.this, "ثيم أزرق", Toast.LENGTH_SHORT).show();
        }});
        findViewById(R.id.themeDark).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("theme", "dark").apply(); Toast.makeText(SettingsActivity.this, "ثيم داكن", Toast.LENGTH_SHORT).show();
        }});
        findViewById(R.id.themeLight).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            prefs.edit().putString("theme", "light").apply(); Toast.makeText(SettingsActivity.this, "ثيم فاتح", Toast.LENGTH_SHORT).show();
        }});

        ListView list = findViewById(R.id.clipboardList);
        displayItems = new ArrayList<>(); keys = new ArrayList<>();
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, displayItems);
        list.setAdapter(adapter);

        loadClipboard();
        
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() { public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
            if (pos >= keys.size()) return;
            String key = keys.get(pos);
            boolean pinned = !prefs.getBoolean(key + "_pinned", false);
            prefs.edit().putBoolean(key + "_pinned", pinned).apply();
            Toast.makeText(SettingsActivity.this, pinned ? "تم التثبيت 📌" : "تم إلغاء التثبيت", Toast.LENGTH_SHORT).show();
            loadClipboard();
        }});
        list.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() { public boolean onItemLongClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
            if (pos >= keys.size()) return true;
            String key = keys.get(pos);
            prefs.edit().remove(key).remove(key + "_time").remove(key + "_pinned").apply();
            Toast.makeText(SettingsActivity.this, "تم الحذف", Toast.LENGTH_SHORT).show();
            loadClipboard();
            return true;
        }});

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
    }

    private void loadClipboard() {
        displayItems.clear(); keys.clear();
        long now = System.currentTimeMillis();
        Map<String, ?> all = prefs.getAll();
        ArrayList<String> sorted = new ArrayList<>(all.keySet());
        java.util.Collections.sort(sorted, java.util.Collections.reverseOrder()); // الأحدث أولاً
        android.content.SharedPreferences.Editor ed = prefs.edit();
        for (String key : sorted) {
            Object val = all.get(key);
            if (key.startsWith("clip_") && !key.endsWith("_time") && !key.endsWith("_pinned")) {
                if (!(val instanceof String)) continue;
                String text = (String) val;
                long time = prefs.getLong(key + "_time", 0);
                boolean pinned = prefs.getBoolean(key + "_pinned", false);
                long days = (now - time) / (1000 * 60 * 60 * 24);
                if (pinned || days <= 2) {
                    displayItems.add((pinned ? "📌 " : "📋 ") + text);
                    keys.add(key);
                } else {
                    ed.remove(key).remove(key + "_time").remove(key + "_pinned");
                }
            }
        }
        ed.apply();
        if (displayItems.isEmpty()) displayItems.add("لا توجد نصوص محفوظة");
        adapter.notifyDataSetChanged();
    }
}
