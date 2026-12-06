package com.apptv.m92;
import android.accessibilityservice.AccessibilityService;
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

    @Override public void onDestroy() { instance = null; shotExec.shutdownNow(); super.onDestroy(); }

    // ================= عرض الشاشة بدون موافقة (Android 11+) =================
    // خدمة إمكانية الوصول تستطيع أخذ لقطة شاشة دون نافذة الموافقة، فيبدأ العرض فور طلبه من الجوال المقترن.
    public static volatile byte[] shot;
    public static volatile long shotTime;
    private volatile boolean shooting;
    private long lastShot;
    private final java.util.concurrent.ExecutorService shotExec = java.util.concurrent.Executors.newSingleThreadExecutor();

    public static boolean canCapture() {
        return instance != null && android.os.Build.VERSION.SDK_INT >= 30;
    }

    public void requestFrame() {
        if (android.os.Build.VERSION.SDK_INT < 30 || shooting) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastShot < 340) return; // حد النظام ~3 لقطات/ثانية
        lastShot = now;
        shooting = true;
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, shotExec, new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    android.hardware.HardwareBuffer hb = r.getHardwareBuffer();
                    try {
                        android.graphics.Bitmap hw = android.graphics.Bitmap.wrapHardwareBuffer(hb, r.getColorSpace());
                        if (hw != null) {
                            android.graphics.Bitmap sw = hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                            hw.recycle();
                            float scale = Math.min(1f, 1280f / Math.max(sw.getWidth(), sw.getHeight()));
                            android.graphics.Bitmap out = scale < 1f
                                ? android.graphics.Bitmap.createScaledBitmap(sw, (int) (sw.getWidth() * scale), (int) (sw.getHeight() * scale), true) : sw;
                            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                            out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, bo);
                            if (out != sw) out.recycle();
                            sw.recycle();
                            shot = bo.toByteArray();
                            shotTime = System.currentTimeMillis();
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        hb.close();
                        shooting = false;
                    }
                }
                @Override public void onFailure(int errorCode) { shooting = false; }
            });
        } catch (Throwable t) { shooting = false; }
    }

    // ================= العرض فوق الشاشة (نص ورسم) =================
    private CastView castView;
    /** مدة بقاء النص أو الرسم على الشاشة بلا تفاعل جديد قبل أن يختفي تلقائياً */
    private static final long CAST_AUTO_HIDE_MS = 15_000;
    private final Runnable autoHideCast = this::hideCast;

    /** يضيف لوحة شفافة فوق كل شيء يعرض الرسم والنص القادمين من الجوال */
    public void showCast() {
        main.post(() -> {
            if (castView != null) { resetCastAutoHide(); return; }
            try {
                castView = new CastView(this);
                WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
                wm.addView(castView, p);
                CastView.current = castView;
                resetCastAutoHide();
            } catch (Exception e) { castView = null; }
        });
    }

    /** يُستدعى عند كل نص أو ضربة رسم جديدة، فيؤجل الاختفاء التلقائي 15 ثانية أخرى. */
    public void resetCastAutoHide() {
        main.removeCallbacks(autoHideCast);
        main.postDelayed(autoHideCast, CAST_AUTO_HIDE_MS);
    }

    public void hideCast() {
        main.post(() -> {
            main.removeCallbacks(autoHideCast);
            if (castView == null) return;
            if (CastView.current == castView) CastView.current = null;
            try { wm.removeView(castView); } catch (Exception ignored) {}
            castView = null;
        });
    }

    // ================= إشعار عائم فوق أي تطبيق =================
    public void showToast(final String title, final String sub, final int icon) {
        main.post(() -> {
            try {
                final View v = android.view.LayoutInflater.from(new android.view.ContextThemeWrapper(this, Themes.res(this))).inflate(R.layout.toast_overlay, null);
                ((ImageView) v.findViewById(R.id.toastIcon)).setImageResource(icon);
                ((android.widget.TextView) v.findViewById(R.id.toastTitle)).setText(title);
                ((android.widget.TextView) v.findViewById(R.id.toastSub)).setText(sub);
                float d = getResources().getDisplayMetrics().density;
                WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
                p.gravity = Gravity.TOP | Gravity.RIGHT;
                p.x = (int) (32 * d);
                p.y = (int) (28 * d);
                wm.addView(v, p);
                v.setAlpha(0f);
                v.setTranslationY(-20 * d);
                v.animate().alpha(1f).translationY(0f).setDuration(260);
                main.postDelayed(() -> v.animate().alpha(0f).translationY(-20 * d).setDuration(300).withEndAction(() -> {
                    try { wm.removeView(v); } catch (Exception ignored) {}
                }), 4500);
            } catch (Exception ignored) {}
        });
    }

    @Override public void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}

    /** يراقب نافذة تأكيد الحذف القياسية لبضع ثوانٍ، ويضغط زر التأكيد فور ظهوره. */
    public void confirmUninstallDialog() {
        watchAndClick(new String[]{"حذف", "إلغاء التثبيت", "موافق", "نعم", "OK", "Uninstall", "DELETE", "YES"});
    }

    /** يراقب نافذة تثبيت APK (قد تظهر مرتين: تحذير المصدر ثم التثبيت نفسه) ويضغط المتابعة/التثبيت تلقائياً. */
    public void confirmInstallDialog() {
        watchAndClick(new String[]{"تثبيت", "التالي", "متابعة", "السماح", "موافق", "نعم",
            "INSTALL", "Install", "NEXT", "Next", "OK", "DONE", "تم"});
    }

    /** يراقب نافذة موافقة بث الشاشة (MediaProjection) ويضغط زر البدء تلقائياً، فلا يحتاج المستخدم للمس التلفاز. */
    public void confirmMirrorDialog() {
        watchAndClick(new String[]{"ابدأ الآن", "بدء الآن", "ابدأ", "بدء", "السماح", "موافق", "نعم", "تشغيل",
            "START NOW", "Start now", "START", "Start", "ALLOW", "Allow", "OK", "YES"});
    }

    private void watchAndClick(String[] labels) {
        new Thread(() -> {
            for (int n = 0; n < 80; n++) { // حتى 20 ثانية، لأن نافذة التثبيت قد تحتاج خطوتين
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null) {
                    AccessibilityNodeInfo btn = findByText(root, labels);
                    if (btn != null) btn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
                try { Thread.sleep(250); } catch (InterruptedException ignored) { return; }
            }
        }).start();
    }

    private AccessibilityNodeInfo findByText(AccessibilityNodeInfo n, String[] labels) {
        if (n == null) return null;
        CharSequence t = n.getText();
        if (n.isClickable() && t != null) {
            String s = t.toString().trim();
            for (String l : labels) if (s.equalsIgnoreCase(l)) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo f = findByText(n.getChild(i), labels);
            if (f != null) return f;
        }
        return null;
    }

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
            cursor.setImageResource(R.drawable.cursor); // مؤشر سهم
            int size = (int) (28 * getResources().getDisplayMetrics().density);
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
        float tip = 28 * getResources().getDisplayMetrics().density / 24f; // رأس السهم عند (5,2)
        int x = (int) (lp.x + 5 * tip), y = (int) (lp.y + 2 * tip);
        // أولاً: العنصر القابل للنقر تحت المؤشر، وهذا يفتح التطبيقات على الواجهات التي لا تستجيب للّمس
        if (clickNodeAt(x, y)) return;
        // احتياطياً: لمسة فعلية على الشاشة
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(x, y);
        gesture(p, 50);
    }

    private boolean clickNodeAt(int x, int y) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo target = findClickable(root, x, y);
        return target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    /** أعمق عنصر قابل للنقر يحتوي النقطة. */
    private AccessibilityNodeInfo findClickable(AccessibilityNodeInfo n, int x, int y) {
        if (n == null) return null;
        android.graphics.Rect r = new android.graphics.Rect();
        n.getBoundsInScreen(r);
        if (!r.contains(x, y)) return null;
        for (int i = n.getChildCount() - 1; i >= 0; i--) {
            AccessibilityNodeInfo f = findClickable(n.getChild(i), x, y);
            if (f != null) return f;
        }
        return n.isClickable() ? n : null;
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
