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
 * Bridge between a Windows desktop batch shortcut and Android applications.
 * Windows writes a package marker in the guest C: filesystem; the foreground
 * XanaOS desktop notices it and launches that package through Android.
 */
final class AndroidAppBridge {
    private static final long POLL_MS = 600L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<MainActivity> desktop = new WeakReference<>(null);

    private static final Runnable POLL = new Runnable() {
        @Override
        public void run() {
            MainActivity host = desktop.get();
            if (host == null || host.isFinishing() || host.isDestroyed()) {
                desktop = new WeakReference<>(null);
                return;
            }
            dispatchOne(host);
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
        desktop = new WeakReference<>(null);
    }

    /** Creates a Windows desktop item which asks the Android host to launch one package. */
    static void createDesktopShortcut(Context context, String packageName, String label) throws IOException {
        if (!safePackage(packageName)) throw new IOException("Identifiant d’application invalide.");

        File root = new File(context.getFilesDir(), "rootfs");
        File desktopFolder = new File(root, "Users/user/Desktop");
        File commandFolder = new File(root, "ProgramData/XanaOS/commands");
        ensureDirectory(desktopFolder);
        ensureDirectory(commandFolder);

        String safeLabel = (label == null ? "Application" : label)
                .replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (safeLabel.isEmpty()) safeLabel = "Application";
        if (safeLabel.length() > 64) safeLabel = safeLabel.substring(0, 64).trim();
        String suffix = Integer.toHexString(packageName.hashCode());
        File shortcut = new File(desktopFolder, safeLabel + " - Android " + suffix + ".bat");

        String marker = "C:\\ProgramData\\XanaOS\\commands\\" + packageName + ".txt";
        String script = "@echo off\r\n"
                + "if not exist \"C:\\ProgramData\\XanaOS\\commands\" mkdir \"C:\\ProgramData\\XanaOS\\commands\" >nul 2>nul\r\n"
                + "> \"" + marker + "\" echo " + packageName + "\r\n";
        try (FileOutputStream out = new FileOutputStream(shortcut, false)) {
            out.write(script.getBytes(StandardCharsets.US_ASCII));
            out.flush();
        }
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
