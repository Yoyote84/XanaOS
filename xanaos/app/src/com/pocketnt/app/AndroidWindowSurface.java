package com.pocketnt.app;

import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded RGBA frame source for an Android task rendered into a VirtualDisplay.
 *
 * The display/task provider owns the VirtualDisplay. This class owns only its output
 * ImageReader and copies each latest frame before releasing the Image, so consumers
 * never retain a buffer that Android may recycle.
 *
 * This is the CPU/readback prototype path. A SurfaceControl/GPU import is the intended
 * optimized path once PocketNT's native compositor can import Android buffers directly.
 */
final class AndroidWindowSurface implements AutoCloseable {
    private static final int MAX_IMAGES = 2;
    private static final long MAX_PIXELS = 16_777_216L;

    interface Listener {
        /** Called on the dedicated frame thread. The frame's RGBA bytes are immutable. */
        void onFrame(Frame frame);

        default void onFailure(Throwable error) { }
    }

    static final class Frame {
        final int width;
        final int height;
        final int rowStride;
        final int pixelStride;
        final long timestampNs;
        private final byte[] rgba;

        Frame(int width, int height, int rowStride, int pixelStride, long timestampNs, byte[] rgba) {
            this.width = width;
            this.height = height;
            this.rowStride = rowStride;
            this.pixelStride = pixelStride;
            this.timestampNs = timestampNs;
            this.rgba = rgba;
        }

        /** Read-only view over RGBA_8888 bytes; row padding is described by rowStride. */
        ByteBuffer pixels() {
            return ByteBuffer.wrap(rgba).asReadOnlyBuffer();
        }

        int byteCount() {
            return rgba.length;
        }

        /** Detect a real rendered app surface rather than an empty/protected black display. */
        boolean hasVisibleContent() {
            ByteBuffer source = pixels();
            int stepX = Math.max(1, width / 80);
            int stepY = Math.max(1, height / 45);
            int visible = 0;
            for (int y = stepY / 2; y < height; y += stepY) {
                int row = y * rowStride;
                for (int x = stepX / 2; x < width; x += stepX) {
                    int offset = row + x * pixelStride;
                    if (offset >= 0 && offset + 2 < source.limit()) {
                        int red = source.get(offset) & 0xFF;
                        int green = source.get(offset + 1) & 0xFF;
                        int blue = source.get(offset + 2) & 0xFF;
                        if (red + green + blue >= 42 && ++visible >= 4) return true;
                    }
                }
            }
            return false;
        }
    }

    private final HandlerThread thread;
    private final Handler handler;
    private final Listener listener;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private ImageReader reader;

    AndroidWindowSurface(int width, int height, Listener listener) {
        validateSize(width, height);
        if (listener == null) throw new IllegalArgumentException("Un écouteur d'images est obligatoire.");
        this.listener = listener;
        thread = new HandlerThread("XanaOS-AndroidWindowFrames");
        thread.start();
        handler = new Handler(thread.getLooper());
        reader = createReader(width, height);
    }

    private ImageReader createReader(int width, int height) {
        ImageReader next = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, MAX_IMAGES);
        next.setOnImageAvailableListener(this::receiveLatest, handler);
        return next;
    }

    Surface surface() {
        synchronized (this) {
            ensureOpen();
            return reader.getSurface();
        }
    }

    synchronized int width() {
        ensureOpen();
        return reader.getWidth();
    }

    synchronized int height() {
        ensureOpen();
        return reader.getHeight();
    }

    private void receiveLatest(ImageReader source) {
        if (closed.get()) return;
        Image image = null;
        Frame frame = null;
        Throwable failure = null;
        try {
            image = source.acquireLatestImage();
            if (image == null) return;
            if (image.getFormat() != PixelFormat.RGBA_8888) {
                throw new IllegalStateException("Format de surface inattendu : " + image.getFormat());
            }
            Image.Plane[] planes = image.getPlanes();
            if (planes == null || planes.length != 1) {
                throw new IllegalStateException("La surface doit exposer un seul plan RGBA.");
            }
            Image.Plane plane = planes[0];
            int width = image.getWidth();
            int height = image.getHeight();
            int rowStride = plane.getRowStride();
            int pixelStride = plane.getPixelStride();
            if (pixelStride < 4 || rowStride < width * pixelStride) {
                throw new IllegalStateException("Pas de trame RGBA exploitable.");
            }
            ByteBuffer sourceBytes = plane.getBuffer().duplicate();
            byte[] copy = new byte[sourceBytes.remaining()];
            sourceBytes.get(copy);
            frame = new Frame(width, height, rowStride, pixelStride, image.getTimestamp(), copy);
        } catch (RuntimeException error) {
            failure = error;
        } finally {
            if (image != null) image.close();
        }

        // Release Android's buffer before calling client code, which may forward the
        // frame to another thread or perform a slow shared-memory copy.
        if (failure != null) {
            report(failure);
        } else if (frame != null && !closed.get()) {
            try {
                listener.onFrame(frame);
            } catch (RuntimeException error) {
                report(error);
            }
        }
    }

    private void report(Throwable error) {
        try {
            listener.onFailure(error);
        } catch (RuntimeException ignored) {
            // Diagnostics must never terminate the frame-drain thread.
        }
    }

    private static void validateSize(int width, int height) {
        if (width < 64 || height < 64 || (long) width * height > MAX_PIXELS) {
            throw new IllegalArgumentException("Dimensions de fenêtre Android hors limites.");
        }
    }

    private void ensureOpen() {
        if (closed.get() || reader == null) throw new IllegalStateException("La surface Android est fermée.");
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        synchronized (this) {
            if (reader != null) {
                reader.setOnImageAvailableListener(null, null);
                reader.close();
                reader = null;
            }
        }
        thread.quitSafely();
    }
}
