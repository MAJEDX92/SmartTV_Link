package com.apptv.m92;
import android.accessibilityservice.AccessibilityService; import android.accessibilityservice.AccessibilityServiceInfo; import android.view.accessibility.AccessibilityEvent; import android.view.KeyEvent; import android.accessibilityservice.GestureDescription; import android.graphics.Path; import android.os.Bundle; import android.view.accessibility.AccessibilityNodeInfo;
public class TvAccessibilityService extends AccessibilityService {
    public static TvAccessibilityService instance;
    @Override public void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
    public void handleKey(String code) {
        if (code.equals("BACK")) performGlobalAction(GLOBAL_ACTION_BACK); else if (code.equals("RECENT")) performGlobalAction(GLOBAL_ACTION_RECENTS); else if (code.equals("HOME")) performGlobalAction(GLOBAL_ACTION_HOME);
        else if (code.equals("UP")) dispatchKey(KeyEvent.KEYCODE_DPAD_UP); else if (code.equals("DOWN")) dispatchKey(KeyEvent.KEYCODE_DPAD_DOWN); else if (code.equals("LEFT")) dispatchKey(KeyEvent.KEYCODE_DPAD_LEFT); else if (code.equals("RIGHT")) dispatchKey(KeyEvent.KEYCODE_DPAD_RIGHT); else if (code.equals("OK")) dispatchKey(KeyEvent.KEYCODE_DPAD_CENTER);
    }
    private void dispatchKey(int code) { try { Runtime.getRuntime().exec(new String[]{"input", "keyevent", String.valueOf(code)}); } catch (Exception e) {} }
    public void typeText(String text) {
        AccessibilityNodeInfo node = getRootInActiveWindow();
        if (node != null) {
            AccessibilityNodeInfo focused = node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused != null) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
        }
    }
    public void showMouse(boolean show) {
        // سيتم تنفيذ حركة الماوس باستخدام GestureDescription
    }
}
