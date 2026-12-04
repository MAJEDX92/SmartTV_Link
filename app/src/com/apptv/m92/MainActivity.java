package com.apptv.m92;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        findViewById(R.id.btnTvMode).setOnClickListener(v -> startActivity(new Intent(this, TvActivity.class)));
        findViewById(R.id.btnRemoteMode).setOnClickListener(v -> startActivity(new Intent(this, RemoteActivity.class)));
    }
}
