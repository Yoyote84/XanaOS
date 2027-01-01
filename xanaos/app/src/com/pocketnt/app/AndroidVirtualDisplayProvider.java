package com.pocketnt.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Creates one public app-owned Android display for every embedded Windows window.
 *
 * The display output is an ImageReader Surface consumed by AndroidWindowSurface. The Windows
 * side is a normal PocketNT Win32 top-level window; its DIB is updated from that frame stream.
 *
 * Only public Android APIs are used here. Focus/task manipulation and arbitrary key injection
 * are intentionally not faked: the system must approve each secondary-display launch, and the
 * opt-in XanaOS accessibility service supplies touch gestures to the selected display.
 */
final class AndroidVirtualDisplayProvider implements AndroidWindowHost.Provider {
    private static final int MAX_WIDTH = 1920;
    private static final int MAX_HEIGHT = 1600;

    private final Context context;
    private final DisplayManager displays;
    private final ActivityManager activities;
    private final Map<Integer, VirtualDisplay> owned = new HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile WeakReference<Activity> launchActivity = new WeakReference<>(null);
    private final Map<Integer, ComponentName> components = new HashMap<>();

    AndroidVirtualDisplayProvider(Context context) {
        this.context = context.getApplicationContext();
        displays = this.context.getSystemService(DisplayManager.class);
        activities = this.context.getSystemService(ActivityManager.class);
    }

    /** Supplies the visible XanaOS Activity that represents the user's launch action. */
    void setLaunchActivity(Activity activity) {
        launchActivity = new WeakReference<>(activity);
    }

    @Override public String name() {
        return "Android VirtualDisplay (public API)";
    }

    @Override public boolean isAvailable() {
        // Android ignores setLaunchDisplayId when this platform feature is absent.
        return displays != null && activities != null
                && context.getPackageManager().hasSystemFeature(
                    PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS);
    }

    @Override public String unavailableReason() {
        if (displays == null) return "DisplayManager n'est pas disponible.";
        if (activities == null) return "ActivityManager n'est pas disponible.";
        return "Ce firmware n'annonce pas FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS. "
                + "Android peut ignorer le choix de l'écran virtuel ou réserver le lancement aux applications privilégiées.";
    }

    @Override
    public int launch(ComponentName component, String label, Surface output,
                      int width, int height, int densityDpi) throws Exception {
        if (component == null || output == null || !output.isValid()) return -1;
        if (width < 64 || height < 64 || width > MAX_WIDTH || height > MAX_HEIGHT
                || densityDpi < 80 || densityDpi > 640) {
            throw new IllegalArgumentException("Dimensions de l'application Android hors limites.");
        }

        final int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC
                | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
                | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY;
        VirtualDisplay virtual = displays.createVirtualDisplay(
                "XanaOS-" + component.getPackageName(),
                width, height, densityDpi, output, flags);
        if (virtual == null || virtual.getDisplay() == null) {
            if (virtual != null) virtual.release();
            throw new IllegalStateException("Android n'a pas créé l'écran virtuel.");
        }

        int displayId = virtual.getDisplay().getDisplayId();
        Activity activity = launchActivity.get();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            virtual.release();
            throw new IllegalStateException("Le bureau XanaOS n'est plus actif pour lancer cette application.");
        }
        Intent launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);

        try {
            if (android.os.Build.VERSION.SDK_INT >= 29 && !isLaunchAllowed(activity, displayId, launch)) {
                throw new SecurityException("Android n'autorise pas ce lancement sur l'écran virtuel.");
            }
            ActivityOptions options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId);
            startActivityOnMainThread(activity, launch, options.toBundle());
            synchronized (this) {
                owned.put(displayId, virtual);
                components.put(displayId, component);
            }
            return displayId;
        } catch (Exception error) {
            virtual.release();
            throw error;
        }
    }

    /** Launch the app normally on the phone display when window mode is unavailable. */
    @Override
    public void launchFullscreen(ComponentName component) throws Exception {
        if (component == null) throw new IllegalArgumentException("Composant Android absent.");
        Activity activity = launchActivity.get();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            throw new IllegalStateException("Le bureau XanaOS n'est plus actif pour ouvrir l'application en plein écran.");
        }
        Intent launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        startActivityOnMainThread(activity, launch, null);
    }

    /**
     * Android multi-display launches are performed from the visible Activity, not an
     * application Context on the filesystem worker. This preserves the user's foreground
     * launch relationship and keeps Activity.startActivity on the main thread.
     */
    private void startActivityOnMainThread(Activity activity, Intent intent, Bundle options)
            throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (activity.isFinishing() || activity.isDestroyed()) {
                throw new IllegalStateException("Le bureau XanaOS a été fermé avant le lancement.");
            }
            activity.startActivity(intent, options);
            return;
        }
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<RuntimeException> failure = new AtomicReference<>();
        if (!main.post(() -> {
            try {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    throw new IllegalStateException("Le bureau XanaOS a été fermé avant le lancement.");
                }
                activity.startActivity(intent, options);
            } catch (RuntimeException error) {
                failure.set(error);
            } finally {
                completed.countDown();
            }
        })) {
            throw new IllegalStateException("Impossible de transmettre le lancement au thread Android principal.");
        }
        try {
            if (!completed.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Le lancement Android n'a pas répondu à temps.");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw error;
        }
        if (failure.get() != null) throw failure.get();
    }

    /** API 29; resolve reflectively so the APK remains loadable on its API 26 minimum. */
    private boolean isLaunchAllowed(Activity activity, int displayId, Intent launch) {
        try {
            Object result = ActivityManager.class
                    .getMethod("isActivityStartAllowedOnDisplay", Context.class, int.class, Intent.class)
                    .invoke(activities, activity, displayId, launch);
            return Boolean.TRUE.equals(result);
        } catch (ReflectiveOperationException error) {
            android.util.Log.w(Kernel.TAG, "Unable to verify secondary-display launch policy.", error);
            return false;
        }
    }

    @Override
    public boolean resize(int displayId, Surface output, int width, int height, int densityDpi) {
        VirtualDisplay virtual;
        synchronized (this) {
            virtual = owned.get(displayId);
        }
        if (virtual == null || output == null || !output.isValid()
                || width < 64 || height < 64 || width > MAX_WIDTH || height > MAX_HEIGHT) {
            return false;
        }
        try {
            virtual.resize(width, height, densityDpi);
            virtual.setSurface(output);
            return true;
        } catch (RuntimeException error) {
            android.util.Log.e(Kernel.TAG, "Redimensionnement de l'écran Android virtuel impossible.", error);
            return false;
        }
    }

    @Override
    public boolean focus(int displayId) {
        synchronized (this) {
            return owned.containsKey(displayId);
        }
    }

    /** Raw InputManager injection needs shell privilege; touch is sent by the opt-in A11y service. */
    @Override public boolean injectMotionEvent(int displayId, MotionEvent event) {
        return false;
    }

    /** Keyboard forwarding is provided by the optional privileged-input backend in a later step. */
    @Override public boolean injectKeyEvent(int displayId, KeyEvent event) {
        return false;
    }

    @Override
    public void close(int displayId) {
        VirtualDisplay virtual;
        synchronized (this) {
            virtual = owned.remove(displayId);
            components.remove(displayId);
        }
        if (virtual != null) {
            try { virtual.setSurface(null); } catch (RuntimeException ignored) { }
            virtual.release();
        }
    }
}
