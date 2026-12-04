package com.apptv.m92;
import android.accessibilityservice.AccessibilityService;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;

public class TvAccessibilityService extends AccessibilityService {
    public static TvAccessibilityService instance;
    private WindowManager wm;
    private ImageView cursor;
    private WindowManager.LayoutParams lp;

    @Override public void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}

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
        try { Runtime.getRuntime().exec(new String[]{"input", "keyevent", String.valueOf(code)}); } catch (Exception e) {}
    }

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
        if (show && cursor == null) {
            cursor = new ImageView(this);
            cursor.setBackgroundColor(Color.parseColor("#FF0000")); // لون المؤشر (أحمر)
            int size = 30; // حجم المؤشر
            lp = new WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = 500; lp.y = 500;
            wm.addView(cursor, lp);
        } else if (!show && cursor != null) {
            wm.removeView(cursor);
            cursor = null;
        }
    }

    public void moveMouse(int dx, int dy) {
        if (cursor != null && lp != null) {
            lp.x += dx; lp.y += dy;
            wm.updateViewLayout(cursor, lp);
        }
    }
}
