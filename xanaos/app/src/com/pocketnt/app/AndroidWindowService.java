package com.pocketnt.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Connects native Win32 window helper requests to Android VirtualDisplay tasks.
 *
 * The native helper is an ordinary Windows GUI process. It creates a real Win32 top-level
 * window, writes a small request/event mailbox in PocketNT's C: root, and displays the RGBA
 * frames written to the shared frame file. PocketNT therefore owns title bars, resize,
 * z-order, taskbar buttons and Alt+Tab without a second Android overlay window.
 */
final class AndroidWindowService {
    private static final String TAG = "XanaOSAndroidWindows";
    private static final int DEFAULT_DPI = 160;
    private static final int MAX_REQUESTS_PER_POLL = 4;
    private static final int MAX_ANDROID_WINDOWS = 4;
    private static final long MAX_GESTURE_MS = 5_000L;
    private static final long WINDOW_RENDER_TIMEOUT_MS = 8_000L;

    static final int OPEN_MODE_AUTO = 0;
    static final int OPEN_MODE_WINDOW = 1;
    static final int OPEN_MODE_FULLSCREEN = 2;
    private static final String APP_PREFS = "xanaos_android_apps";
    private static final String OPEN_MODE_PREFIX = "open_mode:";
    private static final String WINDOW_RESULT_PREFIX = "window_result:";
    private static final String WINDOW_VERSION_PREFIX = "window_version:";

    static String openModePreferenceKey(String packageName) {
        return OPEN_MODE_PREFIX + packageName;
    }

    private static AndroidWindowService instance;

    private final Context context;
    private final SharedPreferences appPreferences;
    private final File windowsDirectory;
    private final AndroidVirtualDisplayProvider provider;
    private final AndroidWindowHost host;
    private final HandlerThread workerThread;
    private final Handler worker;
    private final AtomicBoolean pollQueued = new AtomicBoolean(false);
    private final Map<String, WindowSession> byRequest = new HashMap<>();
    private final Map<Long, WindowSession> byWindow = new HashMap<>();

    private static final class Request {
        final String id;
        final String packageName;
        final ComponentName component;
        final String label;
        final int width;
        final int height;
        final int openMode;

        Request(String id, String packageName, ComponentName component,
                String label, int width, int height, int openMode) {
            this.id = id;
            this.packageName = packageName;
            this.component = component;
            this.label = label;
            this.width = width;
            this.height = height;
            this.openMode = openMode;
        }
    }

    private static final class WindowSession {
        final Request request;
        final AndroidWindowFrameStore frames;
        RandomAccessFile events;
        Path gesture;
        long gestureStarted;
        int lastX;
        int lastY;
        AndroidWindowHost.Window window;
        Runnable renderTimeout;
        boolean fallbackStarted;
        boolean windowConfirmed;

        WindowSession(Request request, AndroidWindowFrameStore frames) {
            this.request = request;
            this.frames = frames;
        }
    }

    static synchronized void start(Context context) {
        if (instance != null) return;
        instance = new AndroidWindowService(context.getApplicationContext());
    }

    static void poll(Context context) {
        AndroidWindowService current;
        synchronized (AndroidWindowService.class) {
            if (instance == null) start(context);
            current = instance;
        }
        if (current == null) return;
        current.setLaunchActivity(context);
        current.schedulePoll();
    }

    private AndroidWindowService(Context context) {
        this.context = context;
        appPreferences = context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE);
        workerThread = new HandlerThread("XanaOS-AndroidWindowService");
        workerThread.start();
        worker = new Handler(workerThread.getLooper());
        windowsDirectory = new File(context.getFilesDir(), "rootfs/ProgramData/XanaOS/windows");
        if (!windowsDirectory.isDirectory()) windowsDirectory.mkdirs();
        provider = new AndroidVirtualDisplayProvider(context);
        host = new AndroidWindowHost(provider, new AndroidWindowHost.Listener() {
            @Override public void onOpened(AndroidWindowHost.Window window) {
                Log.i(TAG, "Opened " + window.label + " on display " + window.displayId);
            }

            @Override public void onFrame(AndroidWindowHost.Window window, AndroidWindowSurface.Frame frame) {
                WindowSession session;
                synchronized (AndroidWindowService.this) {
                    session = byWindow.get(window.id);
                }
                if (session == null) return; // the first frame can beat the open() return
                try {
                    session.frames.write(frame);
                    if (window.hasUsableFrame) confirmUsableWindow(session);
                } catch (IOException | RuntimeException error) {
                    Log.e(TAG, "Frame relay failed for " + session.request.id, error);
                    session.frames.status(3);
                }
            }

            @Override public void onClosed(AndroidWindowHost.Window window) {
                removeWindow(window.id);
            }

            @Override public void onFailure(AndroidWindowHost.Window window, Throwable error) {
                Log.e(TAG, "Android window failure: " + window.label, error);
            }
        });
    }

    private void setLaunchActivity(Context context) {
        if (context instanceof Activity) {
            provider.setLaunchActivity((Activity) context);
        }
    }

    /** Keep filesystem IO, VirtualDisplay calls and image-session setup off the UI thread. */
    private void schedulePoll() {
        if (!pollQueued.compareAndSet(false, true)) return;
        worker.post(() -> {
            try {
                acceptRequests();
                pollEvents();
            } finally {
                pollQueued.set(false);
            }
        });
    }

    private void acceptRequests() {
        File[] requests = windowsDirectory.listFiles((dir, name) -> name.endsWith(".req"));
        if (requests == null || requests.length == 0) return;
        List<File> ordered = new ArrayList<>();
        Collections.addAll(ordered, requests);
        ordered.sort(Comparator.comparingLong(File::lastModified));

        int accepted = 0;
        for (File file : ordered) {
            if (accepted >= MAX_REQUESTS_PER_POLL) break;
            Request request;
            try {
                request = readRequest(file);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Ignoring invalid request " + file.getName(), error);
                file.delete();
                continue;
            }
            file.delete();
            if (request == null) continue;
            synchronized (this) {
                if (byRequest.containsKey(request.id)) continue;
            }
            openRequest(request);
            accepted++;
        }
    }

    private Request readRequest(File file) throws IOException {
        String name = file.getName();
        String id = name.substring(0, name.length() - 4);
        if (!id.matches("[A-Za-z0-9_-]{1,80}")) return null;
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        if (lines.size() < 5) throw new IOException("Demande de fenêtre incomplète.");
        String requestedId = lines.get(0).trim();
        String packageName = lines.get(1).trim();
        String flattened = lines.get(2).trim();
        if (!id.equals(requestedId) || !safePackage(packageName)) {
            throw new IOException("Identifiant ou package Android invalide.");
        }
        ComponentName component = ComponentName.unflattenFromString(flattened);
        if (component == null || !packageName.equals(component.getPackageName())) {
            throw new IOException("Composant Android invalide.");
        }
        int width = parseDimension(lines.get(3), 1024, AndroidWindowFrameStore.MAX_WIDTH);
        int height = parseDimension(lines.get(4), 700, AndroidWindowFrameStore.MAX_HEIGHT);
        String label = lines.size() >= 6 ? lines.get(5).trim() : packageName;
        if (label.isEmpty()) label = packageName;
        if (label.length() > 96) label = label.substring(0, 96);
        int openMode = appPreferences.getInt(openModePreferenceKey(packageName), OPEN_MODE_AUTO);
        if (openMode < OPEN_MODE_AUTO || openMode > OPEN_MODE_FULLSCREEN) openMode = OPEN_MODE_AUTO;
        return new Request(id, packageName, component, label, width, height, openMode);
    }

    private static int parseDimension(String value, int fallback, int maximum) {
        try {
            return Math.max(320, Math.min(maximum, Integer.parseInt(value.trim())));
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static boolean safePackage(String value) {
        return value != null && value.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    private void openRequest(Request request) {
        AndroidWindowFrameStore frames;
        try {
            frames = new AndroidWindowFrameStore(new File(windowsDirectory, request.id + ".frame"));
        } catch (IOException | RuntimeException error) {
            Log.e(TAG, "Unable to allocate frame store for " + request.packageName, error);
            writeFailure(request.id, error.getMessage());
            return;
        }

        if (request.openMode == OPEN_MODE_FULLSCREEN) {
            launchFullscreenFallback(request, frames, null, "Mode plein écran choisi.", false);
            return;
        }
        if (request.openMode == OPEN_MODE_AUTO && previouslyIncompatible(request.packageName)) {
            launchFullscreenFallback(request, frames, null,
                    "Application mémorisée comme incompatible avec les fenêtres.", false);
            return;
        }

        boolean limitReached;
        synchronized (this) {
            limitReached = byRequest.size() >= MAX_ANDROID_WINDOWS;
        }
        if (limitReached) {
            if (request.openMode == OPEN_MODE_AUTO) {
                launchFullscreenFallback(request, frames, null, "Limite de fenêtres atteinte.", false);
            } else {
                failWindowRequest(request, frames,
                        "XanaOS prend actuellement en charge au maximum quatre fenêtres Android.");
            }
            return;
        }

        if (!host.isAvailable()) {
            // This is a device-wide capability limitation, not an app-specific incompatibility.
            // Do not poison the per-package cache; retry automatically after a firmware change.
            launchFullscreenFallback(request, frames, null, host.unavailableReason(), false);
            return;
        }

        try {
            writeApplicationIcon(request);
            WindowSession session = new WindowSession(request, frames);
            File events = new File(windowsDirectory, request.id + ".events");
            if (events.isFile()) session.events = new RandomAccessFile(events, "r");
            AndroidWindowHost.Window window = host.open(
                    request.component, request.label, request.width, request.height, DEFAULT_DPI);
            session.window = window;
            synchronized (this) {
                byRequest.put(request.id, session);
                byWindow.put(window.id, session);
            }
            Log.i(TAG, "Android app window opened; checking rendered content: "
                    + request.packageName + " / display " + window.displayId);
            if (window.hasUsableFrame) {
                confirmUsableWindow(session);
            } else {
                session.renderTimeout = () -> onWindowRenderTimeout(session);
                worker.postDelayed(session.renderTimeout, WINDOW_RENDER_TIMEOUT_MS);
            }
        } catch (Exception error) {
            Log.e(TAG, "Unable to open Android app window " + request.packageName, error);
            if (request.openMode == OPEN_MODE_AUTO) {
                launchFullscreenFallback(request, frames, null,
                        error.getMessage() == null ? "Android a refusé la fenêtre." : error.getMessage(), true);
            } else {
                failWindowRequest(request, frames, error.getMessage());
            }
        }
    }

    private void confirmUsableWindow(WindowSession session) {
        synchronized (session) {
            if (session.fallbackStarted || session.windowConfirmed) return;
            session.windowConfirmed = true;
            if (session.renderTimeout != null) {
                worker.removeCallbacks(session.renderTimeout);
                session.renderTimeout = null;
            }
        }
        // A successful frame proves compatibility even when the user explicitly forced
        // window mode; clear any earlier automatic-mode failure for this package/version.
        rememberWindowCompatibility(session.request.packageName, true);
        Log.i(TAG, "Android window rendered usable content for " + session.request.packageName);
    }

    private void onWindowRenderTimeout(WindowSession session) {
        synchronized (session) {
            if (session.fallbackStarted || session.windowConfirmed || session.window == null) return;
            session.renderTimeout = null;
        }
        if (session.request.openMode == OPEN_MODE_AUTO) {
            launchFullscreenFallback(session.request, session.frames, session,
                    "Aucun contenu exploitable n'est apparu dans l'écran virtuel.", true);
        } else {
            session.frames.status(4);
            writeFailure(session.request.id,
                    "L'application n'a pas produit de contenu visible dans la fenêtre. Essaie le mode Automatique ou Plein écran.");
            Log.w(TAG, "Forced window mode produced no visible frame for " + session.request.packageName);
        }
    }

    private void launchFullscreenFallback(Request request, AndroidWindowFrameStore frames,
                                          WindowSession session, String reason, boolean rememberFailure) {
        if (session != null) {
            synchronized (session) {
                if (session.fallbackStarted || session.windowConfirmed) return;
                session.fallbackStarted = true;
                if (session.renderTimeout != null) {
                    worker.removeCallbacks(session.renderTimeout);
                    session.renderTimeout = null;
                }
            }
        }
        try {
            host.launchFullscreen(request.component);
            if (rememberFailure && request.openMode == OPEN_MODE_AUTO) {
                rememberWindowCompatibility(request.packageName, false);
            }
            if (session != null && session.window != null) {
                session.frames.status(5);
                host.close(session.window.id);
            } else {
                frames.status(5);
                frames.close();
            }
            Log.i(TAG, "Opened " + request.packageName + " fullscreen fallback: " + reason);
            Toast.makeText(context,
                    context.getString(R.string.xanaos_android_windows_fullscreen_fallback, request.label),
                    Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            if (session != null) {
                session.frames.status(4);
            } else {
                frames.status(4);
                frames.close();
            }
            writeFailure(request.id, error.getMessage());
            Log.e(TAG, "Fullscreen fallback failed for " + request.packageName, error);
        }
    }

    private void failWindowRequest(Request request, AndroidWindowFrameStore frames, String detail) {
        frames.status(4);
        frames.close();
        writeFailure(request.id, detail);
    }

    private boolean previouslyIncompatible(String packageName) {
        String version = packageVersion(packageName);
        String savedVersion = appPreferences.getString(WINDOW_VERSION_PREFIX + packageName, "");
        return version.equals(savedVersion)
                && appPreferences.getInt(WINDOW_RESULT_PREFIX + packageName, -1) == 0;
    }

    private void rememberWindowCompatibility(String packageName, boolean supported) {
        appPreferences.edit()
                .putString(WINDOW_VERSION_PREFIX + packageName, packageVersion(packageName))
                .putInt(WINDOW_RESULT_PREFIX + packageName, supported ? 1 : 0)
                .apply();
    }

    private String packageVersion(String packageName) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(packageName, 0);
            return String.valueOf(info.versionName) + ":" + info.lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException error) {
            return "missing";
        } catch (RuntimeException error) {
            return "unknown";
        }
    }

    private void pollEvents() {
        List<WindowSession> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<>(byRequest.values());
        }
        for (WindowSession session : snapshot) pollEvents(session);
    }

    private void pollEvents(WindowSession session) {
        try {
            if (session.events == null) {
                File events = new File(windowsDirectory, session.request.id + ".events");
                if (!events.isFile()) return;
                session.events = new RandomAccessFile(events, "r");
            }
            // Read only complete newline-terminated messages. The native helper appends each
            // event with one WriteFile call; an unfinished tail is left for the next poll.
            while (session.events.getFilePointer() < session.events.length()) {
                long start = session.events.getFilePointer();
                String line = session.events.readLine();
                if (line == null) break;
                if (session.events.getFilePointer() == session.events.length()
                        && !endsWithNewline(session.events)) {
                    session.events.seek(start);
                    break;
                }
                handleEvent(session, line.trim());
                if (session.window == null) return;
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Event mailbox failed for " + session.request.id, error);
        }
    }

    private static boolean endsWithNewline(RandomAccessFile file) throws IOException {
        long end = file.length();
        if (end == 0) return true;
        long current = file.getFilePointer();
        file.seek(end - 1);
        boolean newline = file.read() == '\n';
        file.seek(current);
        return newline;
    }

    private void handleEvent(WindowSession session, String line) {
        if (line.isEmpty()) return;
        String[] parts = line.split(" ");
        try {
            switch (parts[0]) {
                case "D":
                    if (parts.length >= 3) beginGesture(session, integer(parts[1]), integer(parts[2]));
                    break;
                case "M":
                    if (parts.length >= 3) extendGesture(session, integer(parts[1]), integer(parts[2]));
                    break;
                case "U":
                    if (parts.length >= 3) endGesture(session, integer(parts[1]), integer(parts[2]), false);
                    break;
                case "Q":
                    if (parts.length >= 3) {
                        beginGesture(session, integer(parts[1]), integer(parts[2]));
                        endGesture(session, integer(parts[1]), integer(parts[2]), true);
                    }
                    break;
                case "W":
                    if (parts.length >= 4) wheel(session, integer(parts[1]), integer(parts[2]), integer(parts[3]));
                    break;
                case "R":
                    if (parts.length >= 3) resize(session, integer(parts[1]), integer(parts[2]));
                    break;
                case "C":
                    close(session);
                    break;
                case "K":
                case "T":
                    // A plain AccessibilityService cannot synthesize arbitrary hardware key events.
                    // Keep the frame relay working and expose this limitation in diagnostics.
                    session.frames.status(2);
                    break;
                default:
                    break;
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Invalid native window event: " + line, error);
        }
    }

    private static int integer(String value) {
        return Integer.parseInt(value);
    }

    private static float clamp(float value, int limit) {
        return Math.max(0, Math.min(Math.max(0, limit - 1), value));
    }

    private void beginGesture(WindowSession session, int x, int y) {
        session.gesture = new Path();
        session.lastX = (int) clamp(x, session.window.width);
        session.lastY = (int) clamp(y, session.window.height);
        session.gesture.moveTo(session.lastX, session.lastY);
        session.gestureStarted = SystemClock.uptimeMillis();
    }

    private void extendGesture(WindowSession session, int x, int y) {
        if (session.gesture == null) return;
        int nextX = (int) clamp(x, session.window.width);
        int nextY = (int) clamp(y, session.window.height);
        if (nextX != session.lastX || nextY != session.lastY) {
            session.gesture.lineTo(nextX, nextY);
            session.lastX = nextX;
            session.lastY = nextY;
        }
    }

    private void endGesture(WindowSession session, int x, int y, boolean longPress) {
        if (session.gesture == null) beginGesture(session, x, y);
        extendGesture(session, x, y);
        if (session.lastX == x && session.lastY == y) {
            session.gesture.lineTo(session.lastX + 0.1f, session.lastY + 0.1f);
        }
        long duration = SystemClock.uptimeMillis() - session.gestureStarted;
        if (longPress) duration = Math.max(duration, 650L);
        duration = Math.max(70L, Math.min(MAX_GESTURE_MS, duration));
        if (!XanaOSInputAccessibilityService.dispatchTouch(
                session.window.displayId, session.gesture, duration)) {
            session.frames.status(1);
        } else {
            session.frames.status(XanaOSInputAccessibilityService.isConnected() ? 0 : 1);
        }
        session.gesture = null;
    }

    private void wheel(WindowSession session, int x, int y, int delta) {
        int startY = (int) clamp(y + (delta > 0 ? 56 : -56), session.window.height);
        int endY = (int) clamp(y - (delta > 0 ? 56 : -56), session.window.height);
        Path path = new Path();
        path.moveTo(clamp(x, session.window.width), startY);
        path.lineTo(clamp(x, session.window.width), endY);
        if (!XanaOSInputAccessibilityService.dispatchTouch(session.window.displayId, path, 180L)) {
            session.frames.status(1);
        }
    }

    private void resize(WindowSession session, int width, int height) {
        int w = Math.max(320, Math.min(AndroidWindowFrameStore.MAX_WIDTH, width));
        int h = Math.max(240, Math.min(AndroidWindowFrameStore.MAX_HEIGHT, height));
        if (w == session.window.width && h == session.window.height) return;
        if (!host.resize(session.window.id, w, h, DEFAULT_DPI)) {
            session.frames.status(3);
        }
    }

    private void close(WindowSession session) {
        if (session.window != null) host.close(session.window.id);
    }

    private synchronized void removeWindow(long windowId) {
        WindowSession session = byWindow.remove(windowId);
        if (session == null) return;
        if (session.renderTimeout != null) worker.removeCallbacks(session.renderTimeout);
        byRequest.remove(session.request.id);
        try {
            if (session.events != null) session.events.close();
        } catch (IOException ignored) { }
        session.frames.close();
    }

    /**
     * Writes an ICO file containing the Android activity icon as a PNG payload.
     * Windows LoadImageW supports PNG-compressed images inside ICO containers
     * on the supported Windows 10/11 guest images.
     */
    private void writeApplicationIcon(Request request) {
        File target = new File(windowsDirectory, request.id + ".ico");
        Bitmap bitmap = null;
        try {
            Drawable drawable = context.getPackageManager().getActivityIcon(request.component);
            final int size = 48;
            bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);

            ByteArrayOutputStream png = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)) {
                throw new IOException("Impossible d'encoder l'icône Android.");
            }
            byte[] image = png.toByteArray();
            try (FileOutputStream file = new FileOutputStream(target, false);
                 DataOutputStream out = new DataOutputStream(file)) {
                writeLe16(out, 0); // reserved
                writeLe16(out, 1); // icon resource
                writeLe16(out, 1); // one image
                out.writeByte(0);  // width 256 -> 0; this is 48px though, so explicit below
                out.writeByte(0);  // height placeholder; overwritten in ICO below
                out.writeByte(0);  // palette
                out.writeByte(0);  // reserved
                writeLe16(out, 1); // planes
                writeLe16(out, 32); // bits per pixel
                writeLe32(out, image.length);
                writeLe32(out, 22); // ICO directory header size
                out.write(image);
                out.flush();
                file.getFD().sync();
            }
            // ICO uses 0 to represent 256px; patch the 48x48 dimensions in place.
            try (RandomAccessFile patch = new RandomAccessFile(target, "rw")) {
                patch.seek(6);
                patch.write(48);
                patch.write(48);
                patch.getFD().sync();
            }
        } catch (Exception error) {
            target.delete();
            Log.w(TAG, "Unable to export Android icon for " + request.packageName, error);
        } finally {
            if (bitmap != null) bitmap.recycle();
        }
    }

    private static void writeLe16(DataOutputStream out, int value) throws IOException {
        out.writeByte(value & 0xFF);
        out.writeByte((value >>> 8) & 0xFF);
    }

    private static void writeLe32(DataOutputStream out, int value) throws IOException {
        out.writeByte(value & 0xFF);
        out.writeByte((value >>> 8) & 0xFF);
        out.writeByte((value >>> 16) & 0xFF);
        out.writeByte((value >>> 24) & 0xFF);
    }

    private void writeFailure(String id, String detail) {
        try {
            File status = new File(windowsDirectory, id + ".status");
            String safe = detail == null ? "Erreur de lancement Android." : detail.replace('\n', ' ').replace('\r', ' ');
            Files.write(status.toPath(), safe.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) { }
    }
}
