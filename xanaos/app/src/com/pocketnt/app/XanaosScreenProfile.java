package com.pocketnt.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.lang.reflect.Method;

/**
 * Gives the Galaxy Z Flip6's inner and cover displays independent display preferences.
 *
 * The cover panel is close to square; the inner panel is tall in portrait or wide in
 * landscape. Public WindowMetrics are queried reflectively so the APK keeps its Android 10
 * (API 29) compatibility while using the more accurate activity-window bounds on API 30+.
 */
final class XanaosScreenProfile {
    private static final String FLIP6_MODEL = "SM-F741B";
    private static final float COVER_MIN_SHORT_LONG_RATIO = 0.70f;

    static String prefix(Context context) {
        if (!isFlip6()) return "";
        return isCover(context) ? "cover " : "main ";
    }

    static boolean isCover(Context context) {
        if (!isFlip6()) return false;
        int width = 0;
        int height = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && context instanceof Activity) {
            Rect bounds = currentWindowBounds((Activity) context);
            if (bounds != null) {
                width = bounds.width();
                height = bounds.height();
            }
        }
        if (width <= 0 || height <= 0) {
            DisplayMetrics metrics = context.getResources().getDisplayMetrics();
            width = metrics.widthPixels;
            height = metrics.heightPixels;
        }
        if (width <= 0 || height <= 0) return false;
        float shortLongRatio = Math.min(width, height) / (float) Math.max(width, height);
        return shortLongRatio >= COVER_MIN_SHORT_LONG_RATIO;
    }

    /**
     * Uses only public Android APIs, looked up by name to avoid placing API-30 method
     * references in the DEX. This lets the app keep its API-29 compatibility check.
     */
    private static Rect currentWindowBounds(Activity activity) {
        try {
            Class<?> metricsType = Class.forName("android.view.WindowMetrics");
            Method currentMetricsMethod = WindowManager.class.getMethod("getCurrentWindowMetrics");
            Object metrics = currentMetricsMethod.invoke(activity.getWindowManager());
            Method boundsMethod = metricsType.getMethod("getBounds");
            Object bounds = boundsMethod.invoke(metrics);
            return bounds instanceof Rect ? (Rect) bounds : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall back to resource metrics on older Android builds or vendor variations.
            return null;
        }
    }

    private static boolean isFlip6() {
        return "samsung".equalsIgnoreCase(Build.MANUFACTURER)
                && FLIP6_MODEL.equalsIgnoreCase(Build.MODEL);
    }

    private XanaosScreenProfile() { }
}
