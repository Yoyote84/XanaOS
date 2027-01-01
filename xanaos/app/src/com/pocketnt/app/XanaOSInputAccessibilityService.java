package com.pocketnt.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * Opt-in touch bridge for Android apps rendered on XanaOS-owned virtual displays.
 *
 * The service requests gesture dispatch only; it does not request the accessibility
 * window tree or read screen contents. On Android 11+ gestures can target the virtual
 * display ID which hosts the selected Android application.
 */
public final class XanaOSInputAccessibilityService extends AccessibilityService {
    private static volatile XanaOSInputAccessibilityService instance;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Log.i(Kernel.TAG, "XanaOS touch bridge connected.");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // No content retrieval or event inspection is required for pointer forwarding.
    }

    @Override
    public void onInterrupt() {
        // Nothing to cancel: each forwarded pointer gesture is finite.
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    static boolean isConnected() {
        return instance != null;
    }

    static boolean dispatchTouch(int displayId, Path path, long durationMs) {
        XanaOSInputAccessibilityService service = instance;
        if (service == null || path == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return false;
        }
        long duration = Math.max(50L,
                Math.min(durationMs, GestureDescription.getMaxGestureDuration()));
        try {
            GestureDescription.Builder builder = new GestureDescription.Builder();
            // The display-targeting method was added in API 30. Resolve it by name
            // so this service class can still load on the API 26 minimum.
            java.lang.reflect.Method setDisplay = GestureDescription.Builder.class
                    .getMethod("setDisplayId", int.class);
            setDisplay.invoke(builder, displayId);
            GestureDescription gesture = builder
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, duration))
                    .build();
            return service.dispatchGesture(gesture, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription completedGesture) {
                    Log.d(Kernel.TAG, "Touch gesture dispatched to display " + displayId);
                }

                @Override public void onCancelled(GestureDescription cancelledGesture) {
                    Log.w(Kernel.TAG, "Touch gesture cancelled on display " + displayId);
                }
            }, service.main);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(Kernel.TAG, "Unable to dispatch touch to display " + displayId, error);
            return false;
        }
    }

    static boolean openSettings(Context context) {
        try {
            context.startActivity(new android.content.Intent(
                    android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException error) {
            Log.e(Kernel.TAG, "Unable to open accessibility settings.", error);
            return false;
        }
    }
}
