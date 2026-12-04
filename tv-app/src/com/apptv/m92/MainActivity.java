package com.apptv.m92;
import android.app.Activity; import android.content.Context; import android.content.Intent; import android.media.projection.MediaProjectionManager; import android.net.Uri; import android.os.Build; import android.os.Bundle; import android.os.Environment; import android.provider.Settings; import android.view.View; import android.widget.LinearLayout; import android.widget.TextView; import android.widget.Toast;
import java.io.File; import java.net.InetAddress; import java.net.NetworkInterface; import java.util.Collections;

public class MainActivity extends Activity {
    private static final int REQ_MIRROR = 1001;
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

        findViewById(R.id.btnOverlayPermission).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                startActivity(i);
            }
        }});

        findViewById(R.id.btnStartMirror).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ_MIRROR);
        }});

        findViewById(R.id.btnSettings).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
        }});

        loadRecentFiles();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_MIRROR && res == RESULT_OK && data != null) {
            Intent si = new Intent(this, ScreenCaptureService.class);
            si.putExtra("data", data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si); else startService(si);
            Toast.makeText(this, "بدأ بث الشاشة", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadRecentFiles() {
        LinearLayout c = findViewById(R.id.recentFilesContainer); c.removeAllViews();
        File inbox = new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox");
        if (inbox.exists() && inbox.isDirectory()) {
            File[] files = inbox.listFiles();
            if (files != null) for (File f : files) {
                TextView tv = new TextView(this);
                tv.setText((f.isDirectory() ? "📁 " : "📄 ") + f.getName());
                tv.setTextColor(f.isDirectory() ? 0xFFE2E8F0 : 0xFFFFFFFF);
                tv.setTextSize(13f); tv.setPadding(6,6,6,6); c.addView(tv);
            }
        }
        if (c.getChildCount() == 0) { TextView tv = new TextView(this); tv.setText("لا توجد ملفات"); tv.setTextColor(0xFF94A3B8); c.addView(tv); }
    }

    private String getIp() {
        try { for (NetworkInterface intf : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (InetAddress addr : Collections.list(intf.getInetAddresses()))
                if (!addr.isLoopbackAddress() && addr.getHostAddress().indexOf(':') < 0) return addr.getHostAddress();
        } catch (Exception e) {} return "غير متاح";
    }
}
