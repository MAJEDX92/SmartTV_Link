package com.apptv.m92;
import android.app.Activity; import android.content.Intent; import android.net.Uri; import android.os.Build; import android.os.Bundle; import android.os.Environment; import android.provider.Settings; import android.view.View; import android.widget.TextView;
import java.net.InetAddress; import java.net.NetworkInterface; import java.util.Collections;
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
        }});
        findViewById(R.id.btnEnableAccess).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }});
    }
    private String getIp() {
        try { for (NetworkInterface intf : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (InetAddress addr : Collections.list(intf.getInetAddresses()))
                if (!addr.isLoopbackAddress() && addr.getHostAddress().indexOf(':') < 0) return addr.getHostAddress();
        } catch (Exception e) {} return "غير متاح";
    }
}
