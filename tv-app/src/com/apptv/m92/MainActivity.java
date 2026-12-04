package com.apptv.m92;
import android.app.Activity; import android.content.Intent; import android.net.Uri; import android.os.Build; import android.os.Bundle; import android.os.Environment; import android.provider.Settings; import android.view.View; import android.widget.LinearLayout; import android.widget.TextView; import android.widget.Toast;
import java.io.File; import java.net.InetAddress; import java.net.NetworkInterface; import java.util.Collections;
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); setContentView(R.layout.activity_main);
        ((TextView)findViewById(R.id.ipText)).setText("IP: " + getIp());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        }
        findViewById(R.id.btnStartServer).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            Intent si = new Intent(MainActivity.this, ServerService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si); else startService(si);
            Toast.makeText(MainActivity.this, "الخادم يعمل", Toast.LENGTH_SHORT).show();
        }});
        findViewById(R.id.btnEnableAccess).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }});
        findViewById(R.id.btnSettings).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            Toast.makeText(MainActivity.this, "الإعدادات قريباً", Toast.LENGTH_SHORT).show();
        }});
        loadRecentFiles();
    }
    private void loadRecentFiles() {
        LinearLayout c = findViewById(R.id.recentFilesContainer); c.removeAllViews();
        File inbox = new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox");
        if (inbox.exists() && inbox.isDirectory()) {
            File[] files = inbox.listFiles();
            if (files != null) for (File f : files) {
                if (f.isFile()) { TextView tv = new TextView(this); tv.setText("📄 " + f.getName()); tv.setTextColor(0xFFF8FAFC); tv.setTextSize(14f); tv.setPadding(8,8,8,8); c.addView(tv); }
                else if (f.isDirectory()) { TextView tv = new TextView(this); tv.setText("📁 " + f.getName()); tv.setTextColor(0xFF38BDF8); tv.setTextSize(14f); tv.setPadding(8,8,8,8); c.addView(tv); }
            }
        }
        if (c.getChildCount() == 0) { TextView tv = new TextView(this); tv.setText("لا توجد ملفات بعد"); tv.setTextColor(0xFF94A3B8); c.addView(tv); }
    }
    private String getIp() {
        try { for (NetworkInterface intf : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (InetAddress addr : Collections.list(intf.getInetAddresses()))
                if (!addr.isLoopbackAddress() && addr.getHostAddress().indexOf(':') < 0) return addr.getHostAddress();
        } catch (Exception e) {} return "غير متاح";
    }
}
