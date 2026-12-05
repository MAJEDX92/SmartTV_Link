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

    @Override public void onDestroy() { instance = null; super.onDestroy(); }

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
        else if (code.equals("SLEEP") && android.os.Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        else if (code.equals("NOTIFICATIONS")) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }

    // Android 13+ يدعم أوامر الأسهم مباشرة عبر خدمة إمكانية الوصول
    private void dispatchKey(int code) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            int action = -1;
            if (code == KeyEvent.KEYCODE_DPAD_UP) action = GLOBAL_ACTION_DPAD_UP;
            else if (code == KeyEvent.KEYCODE_DPAD_DOWN) action = GLOBAL_ACTION_DPAD_DOWN;
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT) action = GLOBAL_ACTION_DPAD_LEFT;
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) action = GLOBAL_ACTION_DPAD_RIGHT;
            else if (code == KeyEvent.KEYCODE_DPAD_CENTER) action = GLOBAL_ACTION_DPAD_CENTER;
            if (action != -1 && performGlobalAction(action)) return;
        }
        // احتياط للأنظمة الأقدم: الضغط على العنصر المحدد
        if (code == KeyEvent.KEYCODE_DPAD_CENTER) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (f == null) f = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                if (f != null) f.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }
    }

    public boolean typeText(String text) {
        AccessibilityNodeInfo node = getRootInActiveWindow();
        if (node != null) {
            AccessibilityNodeInfo focused = node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused == null) focused = node.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            if (focused != null) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
        }
        return false;
    }

    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

    public void showMouse(final boolean show) {
        main.post(new Runnable() { public void run() { showMouseNow(show); } });
    }

    private void showMouseNow(boolean show) {
        if (show && cursor == null) {
            cursor = new ImageView(this);
            cursor.setBackgroundResource(R.drawable.cursor); // مؤشر دائري متوهج
            int size = (int) (26 * getResources().getDisplayMetrics().density);
            lp = new WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = 500; lp.y = 500;
            wm.addView(cursor, lp);
        } else if (!show && cursor != null) {
            wm.removeView(cursor);
            cursor = null;
        }
    }

    public void moveMouse(final int dx, final int dy) {
        main.post(new Runnable() { public void run() {
            if (cursor == null || lp == null) return;
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            lp.x = Math.max(0, Math.min(dm.widthPixels - 1, lp.x + dx));
            lp.y = Math.max(0, Math.min(dm.heightPixels - 1, lp.y + dy));
            wm.updateViewLayout(cursor, lp);
        }});
    }

    public void clickMouse() {
        if (lp == null) return;
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(lp.x + 2, lp.y + 2);
        gesture(p, 50);
    }

    public void scroll(int amount) {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float x = lp != null ? lp.x : dm.widthPixels / 2f;
        float y = dm.heightPixels / 2f;
        float dist = Math.max(-dm.heightPixels / 3f, Math.min(dm.heightPixels / 3f, amount * 3f));
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(x, y);
        p.lineTo(x, Math.max(1, Math.min(dm.heightPixels - 1, y + dist)));
        gesture(p, 200);
    }

    private void gesture(android.graphics.Path p, long ms) {
        android.accessibilityservice.GestureDescription.Builder b = new android.accessibilityservice.GestureDescription.Builder();
        b.addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(p, 0, ms));
        dispatchGesture(b.build(), null, null);
    }
}
