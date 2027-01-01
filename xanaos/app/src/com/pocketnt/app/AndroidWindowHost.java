package com.pocketnt.app;

import android.content.ComponentName;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lifecycle and input contract for Android applications hosted as PocketNT windows.
 *
 * A Provider is the privileged Android-side implementation: it must create an application
 * display, launch the requested task on it, resize/focus/close that task, and inject input.
 * XanaOS currently supplies a public-API VirtualDisplay provider and a Win32 helper window
 * which reads the shared frame file. Touch uses an opt-in AccessibilityService on Android 11+.
 * Arbitrary keyboard injection and privileged trusted-display/task focus are not yet available;
 * callers must report those limits rather than claim full input compatibility.
 */
final class AndroidWindowHost implements AutoCloseable {
    interface Provider {
        String name();
        boolean isAvailable();
        String unavailableReason();

        /** Create the app display and launch this component on it; return its display ID. */
        int launch(ComponentName component, String label, Surface output,
                   int width, int height, int densityDpi) throws Exception;

        /** Launch the same activity normally on Android's default display. */
        void launchFullscreen(ComponentName component) throws Exception;

        /** Resize/rebind the task output surface. */
        boolean resize(int displayId, Surface output, int width, int height, int densityDpi);

        boolean focus(int displayId);
        boolean injectMotionEvent(int displayId, MotionEvent event);
        boolean injectKeyEvent(int displayId, KeyEvent event);
        void close(int displayId);
    }

    interface Listener {
        void onOpened(Window window);
        void onFrame(Window window, AndroidWindowSurface.Frame frame);
        void onClosed(Window window);
        void onFailure(Window window, Throwable error);
    }

    static final class Window {
        final long id;
        final ComponentName component;
        final String packageName;
        final String label;
        final int displayId;
        volatile int width;
        volatile int height;
        volatile int densityDpi;
        volatile int framesReceived;
        volatile boolean hasUsableFrame;

        private Window(long id, ComponentName component, String label, int displayId,
                       int width, int height, int densityDpi) {
            this.id = id;
            this.component = component;
            this.packageName = component.getPackageName();
            this.label = label == null ? packageName : label;
            this.displayId = displayId;
            this.width = width;
            this.height = height;
            this.densityDpi = densityDpi;
        }
    }

    private final Provider provider;
    private final Listener listener;
    private final AtomicLong ids = new AtomicLong(1);
    private final Map<Long, Entry> windows = new LinkedHashMap<>();
    private volatile boolean closed;

    private static final class Entry {
        final Window window;
        AndroidWindowSurface frames;

        Entry(Window window, AndroidWindowSurface frames) {
            this.window = window;
            this.frames = frames;
        }
    }

    AndroidWindowHost(Provider provider, Listener listener) {
        if (provider == null) throw new IllegalArgumentException("Un fournisseur Android est obligatoire.");
        if (listener == null) throw new IllegalArgumentException("Un écouteur de fenêtres est obligatoire.");
        this.provider = provider;
        this.listener = listener;
    }

    boolean isAvailable() {
        return !closed && provider.isAvailable();
    }

    String unavailableReason() {
        if (closed) return "Le service de fenêtres XanaOS est arrêté.";
        String reason = provider.unavailableReason();
        return reason == null || reason.trim().isEmpty()
                ? "Le fournisseur Android ne permet pas encore l'intégration des fenêtres."
                : reason;
    }

    String providerName() {
        return provider.name();
    }

    Window open(ComponentName component, String label, int width, int height, int densityDpi)
            throws Exception {
        if (component == null) throw new IllegalArgumentException("Composant Android absent.");
        if (!isAvailable()) throw new UnsupportedOperationException(unavailableReason());
        if (width < 64 || height < 64 || densityDpi <= 0) {
            throw new IllegalArgumentException("Dimensions ou densité de fenêtre invalides.");
        }

        long id = ids.getAndIncrement();
        final Window[] holder = new Window[1];
        AndroidWindowSurface frames = new AndroidWindowSurface(width, height,
                new AndroidWindowSurface.Listener() {
                    @Override public void onFrame(AndroidWindowSurface.Frame frame) {
                        Window window = holder[0];
                        if (window != null && !closed) {
                            window.framesReceived++;
                            if (!window.hasUsableFrame && frame.hasVisibleContent()) window.hasUsableFrame = true;
                            listener.onFrame(window, frame);
                        }
                    }

                    @Override public void onFailure(Throwable error) {
                        Window window = holder[0];
                        if (window != null && !closed) listener.onFailure(window, error);
                    }
                });

        int displayId = -1;
        try {
            displayId = provider.launch(component, label, frames.surface(), width, height, densityDpi);
            if (displayId < 0) throw new IllegalStateException("Android n'a pas créé l'écran de l'application.");
            Window window = new Window(id, component, label, displayId, width, height, densityDpi);
            holder[0] = window;
            synchronized (this) {
                if (closed) throw new IllegalStateException("Le service de fenêtres a été arrêté.");
                windows.put(id, new Entry(window, frames));
            }
            listener.onOpened(window);
            return window;
        } catch (Exception error) {
            if (displayId >= 0) {
                try { provider.close(displayId); } catch (RuntimeException closeError) {
                    error.addSuppressed(closeError);
                }
            }
            frames.close();
            throw error;
        }
    }

    void launchFullscreen(ComponentName component) throws Exception {
        if (closed) throw new IllegalStateException("Le service de fenêtres XanaOS est arrêté.");
        provider.launchFullscreen(component);
    }

    boolean resize(long windowId, int width, int height, int densityDpi) {
        Entry entry = get(windowId);
        if (entry == null || width < 64 || height < 64 || densityDpi <= 0) return false;
        AndroidWindowSurface replacement;
        try {
            replacement = new AndroidWindowSurface(width, height, new AndroidWindowSurface.Listener() {
                @Override public void onFrame(AndroidWindowSurface.Frame frame) {
                    if (!closed) listener.onFrame(entry.window, frame);
                }

                @Override public void onFailure(Throwable error) {
                    if (!closed) listener.onFailure(entry.window, error);
                }
            });
        } catch (RuntimeException error) {
            listener.onFailure(entry.window, error);
            return false;
        }

        boolean changed;
        try {
            changed = provider.resize(entry.window.displayId, replacement.surface(), width, height, densityDpi);
        } catch (RuntimeException error) {
            replacement.close();
            listener.onFailure(entry.window, error);
            return false;
        }
        if (!changed) {
            replacement.close();
            return false;
        }

        AndroidWindowSurface previous;
        synchronized (this) {
            Entry current = windows.get(windowId);
            if (closed || current != entry) {
                replacement.close();
                return false;
            }
            previous = current.frames;
            current.frames = replacement;
            entry.window.width = width;
            entry.window.height = height;
            entry.window.densityDpi = densityDpi;
        }
        previous.close();
        return true;
    }

    boolean focus(long windowId) {
        Entry entry = get(windowId);
        return entry != null && provider.focus(entry.window.displayId);
    }

    boolean dispatchMotionEvent(long windowId, MotionEvent event) {
        Entry entry = get(windowId);
        return entry != null && event != null
                && provider.injectMotionEvent(entry.window.displayId, event);
    }

    boolean dispatchKeyEvent(long windowId, KeyEvent event) {
        Entry entry = get(windowId);
        return entry != null && event != null
                && provider.injectKeyEvent(entry.window.displayId, event);
    }

    void close(long windowId) {
        Entry entry;
        synchronized (this) {
            entry = windows.remove(windowId);
        }
        if (entry == null) return;
        try {
            provider.close(entry.window.displayId);
        } catch (RuntimeException error) {
            listener.onFailure(entry.window, error);
        } finally {
            entry.frames.close();
            listener.onClosed(entry.window);
        }
    }

    synchronized List<Window> windows() {
        List<Window> result = new ArrayList<>();
        for (Entry entry : windows.values()) result.add(entry.window);
        return Collections.unmodifiableList(result);
    }

    private synchronized Entry get(long id) {
        return closed ? null : windows.get(id);
    }

    @Override
    public void close() {
        List<Long> ids;
        synchronized (this) {
            if (closed) return;
            closed = true;
            ids = new ArrayList<>(windows.keySet());
        }
        for (Long id : ids) closeAfterShutdown(id);
    }

    private void closeAfterShutdown(long id) {
        Entry entry;
        synchronized (this) {
            entry = windows.remove(id);
        }
        if (entry == null) return;
        try {
            provider.close(entry.window.displayId);
        } catch (RuntimeException error) {
            listener.onFailure(entry.window, error);
        } finally {
            entry.frames.close();
            listener.onClosed(entry.window);
        }
    }
}
