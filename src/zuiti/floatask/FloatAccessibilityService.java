package zuiti.floatask;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;

public class FloatAccessibilityService extends AccessibilityService {
    private static FloatAccessibilityService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) { }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public interface ShotCallback {
        void onShot(android.graphics.Bitmap bmp);
        void onError(String msg);
    }

    public static void capture(ShotCallback cb) {
        ShotCallback mainCb = new ShotCallback() {
            @Override public void onShot(android.graphics.Bitmap bmp) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> cb.onShot(bmp));
            }
            @Override public void onError(String msg) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> cb.onError(msg));
            }
        };
        if (instance == null || android.os.Build.VERSION.SDK_INT < 30) {
            mainCb.onError("无障碍没开");
            return;
        }
        captureDisplay(mainCb, 0);
    }

    private static void captureWindow(int windowId, ShotCallback cb, int attempt) {
        android.util.Log.i("FloatAsk", "captureWindow: id=" + windowId + " attempt=" + attempt);
        try {
            instance.takeScreenshotOfWindow(windowId, instance.getMainExecutor(),
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(AccessibilityService.ScreenshotResult result) {
                            try {
                                android.hardware.HardwareBuffer buffer = result.getHardwareBuffer();
                                if (buffer == null) { cb.onError("截屏返回空"); return; }
                                android.graphics.Bitmap bmp = android.graphics.Bitmap
                                        .wrapHardwareBuffer(buffer, result.getColorSpace());
                                if (bmp == null) { cb.onError("截屏转换失败"); return; }
                                android.graphics.Bitmap copy = bmp.copy(
                                        android.graphics.Bitmap.Config.ARGB_8888, false);
                                bmp.recycle();
                                buffer.close();
                                cb.onShot(copy);
                            } catch (Exception e) {
                                cb.onError("截屏出错：" + e.getMessage());
                            }
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            if (errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT
                                    && attempt < 3) {
                                new android.os.Handler(android.os.Looper.getMainLooper())
                                        .postDelayed(() -> captureWindow(windowId, cb, attempt + 1), 350);
                                return;
                            }
                            if (errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) {
                                captureDisplay(cb, attempt);
                                return;
                            }
                            cb.onError("截屏失败，代码 " + errorCode);
                        }
                    });
        } catch (Exception e) {
            cb.onError("截屏出错：" + e.getMessage());
        }
    }

    private static void captureDisplay(ShotCallback cb, int attempt) {
        try {
            instance.takeScreenshot(android.view.Display.DEFAULT_DISPLAY,
                    java.util.concurrent.Executors.newSingleThreadExecutor(),
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(AccessibilityService.ScreenshotResult result) {
                            try {
                                android.hardware.HardwareBuffer buffer = result.getHardwareBuffer();
                                if (buffer == null) { cb.onError("截屏返回空"); return; }
                                android.graphics.Bitmap bmp = android.graphics.Bitmap
                                        .wrapHardwareBuffer(buffer, result.getColorSpace());
                                if (bmp == null) { cb.onError("截屏转换失败"); return; }
                                android.graphics.Bitmap copy = bmp.copy(
                                        android.graphics.Bitmap.Config.ARGB_8888, false);
                                bmp.recycle();
                                buffer.close();
                                cb.onShot(copy);
                            } catch (Exception e) {
                                cb.onError("截屏出错：" + e.getMessage());
                            }
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            if (errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT
                                    && attempt < 3) {
                                new android.os.Handler(android.os.Looper.getMainLooper())
                                        .postDelayed(() -> captureDisplay(cb, attempt + 1), 350);
                                return;
                            }
                            cb.onError("截屏失败，代码 " + errorCode);
                        }
                    });
        } catch (Exception e) {
            cb.onError("截屏出错：" + e.getMessage());
        }
    }

    public static boolean tapAt(int x, int y) {
        if (instance == null) return false;
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x, y);
        android.accessibilityservice.GestureDescription gesture =
                new android.accessibilityservice.GestureDescription.Builder()
                        .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 120))
                        .build();
        return instance.dispatchGesture(gesture, null, null);
    }

    public static boolean tapInputBox() {
        if (instance == null) return false;
        for (android.view.accessibility.AccessibilityWindowInfo win : instance.getWindows()) {
            if (win.getDisplayId() != android.view.Display.DEFAULT_DISPLAY) continue;
            if (win.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = win.getRoot();
            if (root == null) continue;
            String pkg = String.valueOf(root.getPackageName());
            if ("zuiti.floatask".equals(pkg)) continue;
            android.graphics.Rect bounds = new android.graphics.Rect();
            root.getBoundsInScreen(bounds);
            root.recycle();
            if (bounds.isEmpty()) continue;
            android.accessibilityservice.GestureDescription gesture = new android.accessibilityservice.GestureDescription.Builder()
                    .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(
                            new android.graphics.Path() {{
                                moveTo(bounds.centerX(), bounds.bottom - bounds.height() / 8);
                            }}, 0, 600))
                    .build();
            return instance.dispatchGesture(gesture, null, null);
        }
        return false;
    }

    public static boolean insertText(String text) {
        if (instance == null) return false;
        for (android.view.accessibility.AccessibilityWindowInfo win : instance.getWindows()) {
            if (win.getDisplayId() != android.view.Display.DEFAULT_DISPLAY) continue;
            if (win.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = win.getRoot();
            if (root == null) continue;
            String pkg = String.valueOf(root.getPackageName());
            int childCount = root.getChildCount();
            android.util.Log.i("FloatAsk", "insert win: pkg=" + pkg + " children=" + childCount);
            if ("zuiti.floatask".equals(pkg)) continue;
            AccessibilityNodeInfo target = findEditable(root);
            if (target != null) {
                target.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                android.os.Bundle args = new android.os.Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
            root.recycle();
        }
        return false;
    }

    private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node.isFocused() && node.isEditable()) return node;
        if (node.isEditable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            AccessibilityNodeInfo found = findEditable(child);
            if (found != null) {
                child.recycle();
                return found;
            }
            child.recycle();
        }
        return null;
    }
}
