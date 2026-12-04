package com.apptv.m92;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.KeyEvent;

public class TvAccessibilityService extends AccessibilityService {
    public static TvAccessibilityService instance;

    @Override public void onServiceConnected() { instance = this; }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    public void handleKey(String code) {
        if (code.equals("BACK")) performGlobalAction(GLOBAL_ACTION_BACK);
        else if (code.equals("RECENT")) performGlobalAction(GLOBAL_ACTION_RECENTS);
        else if (code.equals("HOME")) performGlobalAction(GLOBAL_ACTION_HOME);
        else if (code.equals("UP")) dispatchKey(KeyEvent.KEYCODE_DPAD_UP);
        else if (code.equals("DOWN")) dispatchKey(KeyEvent.KEYCODE_DPAD_DOWN);
        else if (code.equals("LEFT")) dispatchKey(KeyEvent.KEYCODE_DPAD_LEFT);
        else if (code.equals("RIGHT")) dispatchKey(KeyEvent.KEYCODE_DPAD_RIGHT);
        else if (code.equals("OK")) dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER);
    }

    private void dispatchKey(int code) {
        try {
            Runtime.getRuntime().exec(new String[]{"input", "keyevent", String.valueOf(code)});
        } catch (Exception e) {}
    }
}
