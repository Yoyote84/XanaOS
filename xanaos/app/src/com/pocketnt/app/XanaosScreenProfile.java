package com.pocketnt.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;

/**
 * Gives the Galaxy Z Flip6's inner and cover displays independent display preferences.
 *
 * The cover panel is close to square; the inner panel is tall in portrait or wide in
 * landscape. This uses public window metrics only and deliberately avoids Samsung-private APIs.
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
            Rect bounds = ((Activity) context).getWindowManager().getCurrentWindowMetrics().getBounds();
            width = bounds.width();
            height = bounds.height();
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

    private static boolean isFlip6() {
        return "samsung".equalsIgnoreCase(Build.MANUFACTURER)
                && FLIP6_MODEL.equalsIgnoreCase(Build.MODEL);
    }

    private XanaosScreenProfile() { }
}
