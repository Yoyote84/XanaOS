package com.pocketnt.app;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Bridge between PocketNT's native Win32 program launcher and Android applications.
 * The Android catalogue starts XanaOSAndroid.exe through the existing PocketNT socket;
 * desktop batch shortcuts invoke the same helper. A small legacy marker reader is kept
 * so shortcuts created by older XanaOS builds continue to work.
 */
final class AndroidAppBridge {
    private static final long POLL_MS = 80L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<MainActivity> desktop = new WeakReference<>(null);
    private static final int MAX_PENDING_LAUNCH_ATTEMPTS = 40;
    private static String pendingWindowsCommand;
    private static int pendingLaunchAttempts;

    private static final Runnable POLL = new Runnable() {
        @Override
        public void run() {
            MainActivity host = desktop.get();
            if (host == null || host.isFinishing() || host.isDestroyed()) {
                desktop = new WeakReference<>(null);
                return;
            }
            dispatchPendingWindow(host); // wait until the desktop session is active again
            dispatchOne(host); // legacy shortcuts created by older XanaOS versions
            AndroidWindowService.poll(host);
            MAIN.postDelayed(this, POLL_MS);
        }
    };

    private AndroidAppBridge() { }

    static void start(MainActivity activity) {
        desktop = new WeakReference<>(activity);
        MAIN.removeCallbacks(POLL);
        MAIN.post(POLL);
    }

    static void stop(MainActivity activity) {
        if (desktop.get() != activity) return;
        MAIN.removeCallbacks(POLL);
        // Keep the weak reference while MainActivity is merely paused (for example
        // while the Android catalogue is open). It is still the live PocketNT host
        // that receives the Win32 launch command. Drop it only when the activity ends.
        if (activity.isFinishing() || activity.isDestroyed()) {
            desktop = new WeakReference<>(null);
            synchronized (AndroidAppBridge.class) {
                pendingWindowsCommand = null;
                pendingLaunchAttempts = 0;
            }
        }
    }

    /** Launches a real Win32 helper window; Android remains the renderer of the app task. */
    static void launchEmbedded(Context context, String packageName,
                               android.content.ComponentName component, String label) throws IOException {
        if (!safePackage(packageName) || component == null
                || !packageName.equals(component.getPackageName())) {
            throw new IOException("Identifiant ou composant Android invalide.");
        }
        MainActivity host = desktop.get();
        if (host == null || host.isFinishing() || host.isDestroyed()) {
            throw new IOException("Le bureau XanaOS n'est pas actif.");
        }
        String safeLabel = safeLabel(label);
        String command = "C:\\Windows\\System32\\XanaOSAndroid.exe\t"
                + packageName + "\t" + component.flattenToString() + "\t" + safeLabel;
        synchronized (AndroidAppBridge.class) {
            if (pendingWindowsCommand != null) {
                throw new IOException("Une ouverture Android est déjà en attente.");
            }
            pendingWindowsCommand = command;
            pendingLaunchAttempts = 0;
        }
        // AndroidAppsActivity returns to the desktop after this call. The command is
        // sent only by the next foreground poll, after MainActivity has resumed.
    }

    private static void dispatchPendingWindow(MainActivity host) {
        final String command;
        synchronized (AndroidAppBridge.class) {
            command = pendingWindowsCommand;
        }
        if (command == null) return;
        try {
            host.startWindowsProgram(command);
            synchronized (AndroidAppBridge.class) {
                if (command.equals(pendingWindowsCommand)) {
                    pendingWindowsCommand = null;
                    pendingLaunchAttempts = 0;
                }
            }
        } catch (IllegalStateException notReady) {
            boolean expired = false;
            synchronized (AndroidAppBridge.class) {
                if (command.equals(pendingWindowsCommand)) {
                    pendingLaunchAttempts++;
                    expired = pendingLaunchAttempts >= MAX_PENDING_LAUNCH_ATTEMPTS;
                    if (expired) {
                        pendingWindowsCommand = null;
                        pendingLaunchAttempts = 0;
                    }
                }
            }
            if (expired) showPendingLaunchError(host, notReady);
        } catch (RuntimeException failure) {
            synchronized (AndroidAppBridge.class) {
                if (command.equals(pendingWindowsCommand)) {
                    pendingWindowsCommand = null;
                    pendingLaunchAttempts = 0;
                }
            }
            showPendingLaunchError(host, failure);
        }
    }

    private static void showPendingLaunchError(MainActivity host, RuntimeException error) {
        String detail = error.getMessage() == null ? "Session PocketNT indisponible." : error.getMessage();
        Toast.makeText(host,
                host.getString(R.string.xanaos_android_windows_launch_failed, detail),
                Toast.LENGTH_LONG).show();
    }

    /** Creates a Windows desktop shortcut that launches the same native window helper. */
    static void createDesktopShortcut(Context context, String packageName,
                                      android.content.ComponentName component, String label) throws IOException {
        if (!safePackage(packageName) || component == null
                || !packageName.equals(component.getPackageName())) {
            throw new IOException("Identifiant ou composant Android invalide.");
        }
        File root = new File(context.getFilesDir(), "rootfs");
        File desktopFolder = new File(root, "Users/user/Desktop");
        ensureDirectory(desktopFolder);

        String safe = safeLabel(label);
        String suffix = Integer.toHexString((packageName + component.flattenToString()).hashCode());
        File shortcut = new File(desktopFolder, safe + " - Android " + suffix + ".bat");
        String executable = "C:\\Windows\\System32\\XanaOSAndroid.exe";
        String script = "@echo off\r\n"
                + "start \"\" \"" + executable + "\" "
                + "\"" + packageName + "\" "
                + "\"" + component.flattenToString() + "\" "
                + "\"" + safe + "\"\r\n";
        try (FileOutputStream out = new FileOutputStream(shortcut, false)) {
            out.write(script.getBytes(StandardCharsets.US_ASCII));
            out.flush();
        }
    }

    private static String safeLabel(String label) {
        String safe = (label == null ? "Application" : label)
                .replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (safe.isEmpty()) safe = "Application";
        return safe.length() > 64 ? safe.substring(0, 64).trim() : safe;
    }

    private static void dispatchOne(MainActivity host) {
        File folder = new File(host.getFilesDir(), "rootfs/ProgramData/XanaOS/commands");
        File[] markers = folder.listFiles((dir, name) -> name.endsWith(".txt"));
        if (markers == null || markers.length == 0) return;
        Arrays.sort(markers, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));

        for (File marker : markers) {
            String packageName;
            try (FileInputStream in = new FileInputStream(marker)) {
                byte[] bytes = new byte[(int) Math.min(Math.max(marker.length(), 1), 256)];
                int count = in.read(bytes);
                if (count <= 0) continue; // the guest may still be writing the marker
                packageName = new String(bytes, 0, count, StandardCharsets.UTF_8).trim();
            } catch (IOException | RuntimeException error) {
                continue;
            }
            if (!safePackage(packageName)) {
                marker.delete();
                continue;
            }

            marker.delete();
            Intent launch = host.getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch == null) {
                Toast.makeText(host, host.getString(R.string.xanaos_android_apps_unavailable, packageName),
                        Toast.LENGTH_LONG).show();
                continue;
            }
            try {
                host.startActivity(launch);
            } catch (RuntimeException error) {
                Toast.makeText(host, host.getString(R.string.xanaos_android_apps_unavailable, packageName),
                        Toast.LENGTH_LONG).show();
            }
            return;
        }
    }

    private static boolean safePackage(String value) {
        return value != null && value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    private static void ensureDirectory(File folder) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory())
            throw new IOException("Impossible de créer " + folder.getAbsolutePath());
        if (!folder.canWrite()) throw new IOException("Dossier non accessible en écriture : " + folder.getAbsolutePath());
    }
}
