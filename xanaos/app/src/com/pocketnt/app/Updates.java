package com.pocketnt.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * XanaOS public-release updater. It downloads and verifies the signed APK,
 * then hands an install session to Android. Android remains responsible for
 * user confirmation and signing-certificate compatibility.
 */
final class Updates {
    private static final String REPO = "Yoyote84/XanaOS";
    static final String PAGE = "https://github.com/" + REPO + "/releases/latest";
    private static final String APP_ID = "com.xanaos.launcher";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final int MAX_DOWNLOAD = 300 * 1024 * 1024;
    private static final int MAX_NOTES = 1 << 20;
    private static final long DAY = 24 * 3600 * 1000L;
    private static final Pattern TAG = Pattern.compile("^v(\\d+\\.\\d+\\.\\d+)$");
    private static final Pattern CHECKSUM = Pattern.compile("^([0-9a-fA-F]{64})\\s+\\*?(.+)$");

    /** Retained for the upstream development/test hooks. */
    static String pretendCurrent, pretendLatest;
    private static volatile String lastCheckError;

    private Updates() { }

    private static final class Release {
        final String version;
        final String notes;
        final String apkUrl;
        final String checksumsUrl;
        final String apkName;
        final String digest;

        Release(String version, String notes, String apkUrl, String checksumsUrl,
                String apkName, String digest) {
            this.version = version;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.checksumsUrl = checksumsUrl;
            this.apkName = apkName;
            this.digest = digest;
        }
    }

    static String version(Context context) {
        if (pretendCurrent != null) return pretendCurrent;
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "0.0.0" : info.versionName;
        } catch (PackageManager.NameNotFoundException error) {
            throw new IllegalStateException(error);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    private static boolean on(Context context) {
        return prefs(context).getBoolean("look for updates", true);
    }

    static String known(Context context) {
        String latest = prefs(context).getString("latest version", null);
        return latest != null && newer(latest, version(context)) ? latest : null;
    }

    /** Automatic check, at most once every 24 hours. */
    static void look(Activity activity) {
        long now = System.currentTimeMillis();
        long last = prefs(activity).getLong("looked for updates", 0);
        if (!on(activity) || (now >= last && now - last < DAY)) return;
        ask(activity, release -> {
            if (release == null) return;
            prefs(activity).edit().putLong("looked for updates", System.currentTimeMillis()).apply();
            prefs(activity).edit().putString("latest version", release.version).apply();
            if (newer(release.version, version(activity))
                    && !release.version.equals(prefs(activity).getString("skipped update", null))) {
                offer(activity, release, true);
            }
        });
    }

    /** User-requested check from More -> Check for a new version. */
    static void lookNow(Activity activity) {
        Toast.makeText(activity, R.string.update_looking, Toast.LENGTH_SHORT).show();
        ask(activity, release -> {
            if (release != null && newer(release.version, version(activity))) {
                offer(activity, release, false);
                return;
            }
            boolean enabled = on(activity);
            String message = activity.getString(R.string.update_yours, version(activity)) + "\n"
                    + activity.getString(enabled ? R.string.update_is_on : R.string.update_is_off);
            if (lastCheckError != null) message += "\n\n" + lastCheckError;
            new AlertDialog.Builder(activity)
                    .setTitle(lastCheckError == null ? R.string.update_none : R.string.update_unknown)
                    .setMessage(message)
                    .setNeutralButton(enabled ? R.string.update_turn_off : R.string.update_turn_on,
                            (dialog, which) -> turn(activity, !enabled))
                    .setPositiveButton(R.string.close, null)
                    .show();
        });
    }

    private static void turn(Activity activity, boolean enabled) {
        prefs(activity).edit().putBoolean("look for updates", enabled).apply();
        Toast.makeText(activity, enabled ? R.string.update_is_on : R.string.update_is_off,
                Toast.LENGTH_LONG).show();
    }

    private interface Answer { void done(Release release); }

    private static void ask(Activity activity, Answer callback) {
        new Thread(() -> {
            Release release = null;
            lastCheckError = null;
            try {
                release = pretendLatest == null ? latest() : latestForTest(activity, pretendLatest);
                if (release != null) {
                    prefs(activity).edit().putString("latest version", release.version).apply();
                }
            } catch (Exception error) {
                lastCheckError = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                Log.w(Kernel.TAG, "XanaOS update check failed", error);
            }
            final Release result = release;
            activity.runOnUiThread(() -> {
                if (!activity.isDestroyed() && !activity.isFinishing()) callback.done(result);
            });
        }, "xanaos-update-check").start();
    }

    private static Release latestForTest(Context context, String version) {
        return new Release(version, "", "", "", "XanaOS-" + version + ".apk", null);
    }

    private static Release latest() throws IOException, JSONException {
        JSONObject json = new JSONObject(read(API, 2 * 1024 * 1024));
        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return null;
        Matcher tag = TAG.matcher(json.optString("tag_name", ""));
        if (!tag.matches()) throw new IOException("La release GitHub ne porte pas un tag vX.Y.Z stable.");
        String version = tag.group(1);
        String apkName = "XanaOS-" + version + ".apk";
        JSONArray assets = json.optJSONArray("assets");
        if (assets == null) throw new IOException("La release ne contient aucun fichier.");

        String apkUrl = null, sumsUrl = null, digest = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.optString("name", "");
            if (apkName.equals(name)) {
                apkUrl = asset.optString("browser_download_url", null);
                digest = asset.optString("digest", null);
                if (digest != null && digest.startsWith("sha256:")) digest = digest.substring(7);
                else digest = null;
                long size = asset.optLong("size", 0);
                if (size <= 0 || size > MAX_DOWNLOAD) throw new IOException("Taille de l’APK invalide.");
            } else if ("SHA256SUMS.txt".equals(name)) {
                sumsUrl = asset.optString("browser_download_url", null);
            }
        }
        if (apkUrl == null || sumsUrl == null) {
            throw new IOException("La release doit contenir l’APK et SHA256SUMS.txt.");
        }
        return new Release(version, json.optString("body", ""), apkUrl, sumsUrl, apkName, digest);
    }

    private static void offer(Activity activity, Release release, boolean automatic) {
        StringBuilder message = new StringBuilder(activity.getString(R.string.update_about, version(activity)));
        if (Session.get(activity).running()) message.append(' ').append(activity.getString(R.string.update_save));
        if (release.notes != null && !release.notes.trim().isEmpty()) {
            message.append("\n\n").append(release.notes.trim());
        } else {
            message.append("\n\n").append(activity.getString(R.string.update_no_news));
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.update_title, release.version))
                .setMessage(message.toString())
                .setPositiveButton(R.string.update_now, (d, w) -> downloadAndInstall(activity, release))
                .setNegativeButton(R.string.later, null);
        if (automatic) {
            dialog.setNeutralButton(R.string.update_skip,
                    (d, w) -> prefs(activity).edit().putString("skipped update", release.version).apply());
        }
        dialog.show();
    }

    private static void downloadAndInstall(Activity activity, Release release) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.xanaos_update_permission_title)
                    .setMessage(R.string.xanaos_update_permission_message)
                    .setNegativeButton(R.string.later, null)
                    .setPositiveButton(R.string.xanaos_update_open_settings, (dialog, which) -> {
                        try {
                            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName())));
                        } catch (RuntimeException error) {
                            Toast.makeText(activity, R.string.xanaos_update_settings_failed, Toast.LENGTH_LONG).show();
                        }
                    }).show();
            return;
        }

        ProgressDialog progress = new ProgressDialog(activity);
        progress.setTitle(R.string.xanaos_update_downloading);
        progress.setMessage(activity.getString(R.string.xanaos_update_preparing));
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);
        progress.setProgress(0);
        progress.setCancelable(true);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        progress.setOnCancelListener(dialog -> cancelled.set(true));
        progress.show();

        new Thread(() -> {
            try {
                File folder = new File(activity.getCacheDir(), "updates");
                if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
                    throw new IOException("Impossible de créer le dossier temporaire.");
                }
                File apk = new File(folder, release.apkName);
                File temporary = new File(folder, release.apkName + ".part");
                String expected = release.digest;
                if (expected == null) expected = expectedChecksum(release, cancelled, activity, progress);
                download(release.apkUrl, temporary, cancelled, activity, progress);
                String actual = sha256(temporary);
                if (!expected.equalsIgnoreCase(actual)) {
                    temporary.delete();
                    throw new IOException("La somme SHA-256 de l’APK ne correspond pas à la release.");
                }
                verifyArchive(activity, temporary, release.version);
                if (apk.exists() && !apk.delete()) throw new IOException("Impossible de remplacer l’ancienne APK temporaire.");
                if (!temporary.renameTo(apk)) throw new IOException("Impossible de finaliser le téléchargement.");
                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    install(activity, apk, release.version);
                });
            } catch (Exception error) {
                Log.e(Kernel.TAG, "XanaOS update download failed", error);
                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!cancelled.get() && !activity.isFinishing()) {
                        new AlertDialog.Builder(activity)
                                .setTitle(R.string.xanaos_update_failed_title)
                                .setMessage(activity.getString(R.string.xanaos_update_failed_message, error.getMessage()))
                                .setPositiveButton(R.string.close, null).show();
                    }
                });
            }
        }, "xanaos-update-download").start();
    }

    private static String expectedChecksum(Release release, AtomicBoolean cancelled,
                                            Activity activity, ProgressDialog progress) throws IOException {
        String sums = read(release.checksumsUrl, 256 * 1024);
        for (String line : sums.split("\\r?\\n")) {
            Matcher match = CHECKSUM.matcher(line.trim());
            if (match.matches() && match.group(2).trim().endsWith(release.apkName)) {
                return match.group(1).toLowerCase(Locale.ROOT);
            }
        }
        throw new IOException("SHA256SUMS.txt ne contient pas l’empreinte de " + release.apkName);
    }

    private static void download(String address, File destination, AtomicBoolean cancelled,
                                 Activity activity, ProgressDialog progress) throws IOException {
        HttpURLConnection connection = open(address);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("Téléchargement GitHub : HTTP " + code);
            int total = connection.getContentLength();
            if (total > MAX_DOWNLOAD) throw new IOException("L’APK dépasse la taille maximale autorisée.");
            long received = 0;
            byte[] buffer = new byte[32 * 1024];
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(destination)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (cancelled.get()) throw new IOException("Téléchargement annulé.");
                    received += count;
                    if (received > MAX_DOWNLOAD) throw new IOException("L’APK dépasse la taille maximale autorisée.");
                    output.write(buffer, 0, count);
                    if (total > 0) {
                        int percent = (int) Math.min(100, received * 100 / total);
                        activity.runOnUiThread(() -> {
                            if (progress.isShowing()) progress.setProgress(percent);
                        });
                    }
                }
                output.getFD().sync();
            }
            if (received == 0) throw new IOException("GitHub a renvoyé un fichier vide.");
        } finally {
            connection.disconnect();
        }
    }

    private static void verifyArchive(Activity activity, File apk, String expectedVersion) throws IOException {
        PackageManager manager = activity.getPackageManager();
        PackageInfo archive = manager.getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        if (archive == null || archive.applicationInfo == null) throw new IOException("Le fichier téléchargé n’est pas une APK Android valide.");
        if (!APP_ID.equals(archive.packageName)) throw new IOException("Identifiant de paquet inattendu : " + archive.packageName);
        if (!expectedVersion.equals(archive.versionName)) throw new IOException("La version de l’APK ne correspond pas à la release GitHub.");
        try {
            PackageInfo installed = manager.getPackageInfo(APP_ID, 0);
            if (archive.versionCode <= installed.versionCode) throw new IOException("Cette APK n’est pas plus récente que la version installée.");
        } catch (PackageManager.NameNotFoundException error) {
            throw new IOException("XanaOS n’est plus installé ; utilise l’APK de secours de la release.", error);
        }
    }

    private static void install(Activity activity, File apk, String version) {
        PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
        int sessionId = -1;
        try {
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(APP_ID);
            // With REQUEST_INSTALL_PACKAGES declared and approved, Android's documented
            // USER_ACTION_UNSPECIFIED default behaves as USER_ACTION_REQUIRED. Keep this
            // path API-26 compatible without a direct API-31 method reference.
            sessionId = installer.createSession(params);
            PackageInstaller.Session session = installer.openSession(sessionId);
            try {
                try (InputStream input = new FileInputStream(apk);
                     OutputStream output = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    session.fsync(output);
                }
                Intent callback = new Intent(activity, UpdateInstallReceiver.class)
                        .setAction(UpdateInstallReceiver.ACTION)
                        .setData(Uri.parse("xanaos-update://install/" + sessionId));
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
                PendingIntent pending = PendingIntent.getBroadcast(activity, sessionId, callback, flags);
                session.commit(pending.getIntentSender());
            } finally {
                session.close();
            }
            Toast.makeText(activity, activity.getString(R.string.xanaos_update_install_started, version),
                    Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            if (sessionId >= 0) {
                try { installer.abandonSession(sessionId); } catch (RuntimeException ignored) { }
            }
            Log.e(Kernel.TAG, "XanaOS PackageInstaller session failed", error);
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.xanaos_update_failed_title)
                    .setMessage(activity.getString(R.string.xanaos_update_install_failed, error.getMessage()))
                    .setPositiveButton(R.string.close, null).show();
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte value : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return hex.toString();
    }

    /** Keeps PocketNT's package-visible bounded reader used by its Windows setup catalogue. */
    static String read(String address) throws IOException {
        return read(address, MAX_NOTES);
    }

    private static String read(String address, int limit) throws IOException {
        HttpURLConnection connection = open(address);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("GitHub : HTTP " + code);
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > limit) throw new IOException("Réponse GitHub trop volumineuse.");
                    output.write(buffer, 0, count);
                }
                return output.toString("UTF-8");
            }
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setInstanceFollowRedirects(true);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "XanaOS");
        connection.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream");
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        return connection;
    }

    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int left = number(x, i), right = number(y, i);
            if (left != right) return left > right;
        }
        return false;
    }

    private static int number(String[] parts, int index) {
        try {
            return index < parts.length ? Integer.parseInt(parts[index]) : 0;
        } catch (NumberFormatException error) {
            return 0;
        }
    }
}
