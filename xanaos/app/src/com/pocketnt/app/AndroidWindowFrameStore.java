package com.pocketnt.app;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;

/**
 * Shared-memory-like frame file read by the native Win32 window helper.
 *
 * The file has a fixed sparse size, so resizing an Android app never truncates a
 * mapping that the Win32 process already holds. Sequence is a cross-process seqlock:
 * odd while pixels are being written, even when a complete frame is available.
 */
final class AndroidWindowFrameStore implements AutoCloseable {
    static final int MAGIC = 0x58414E41; // XANA
    static final int VERSION = 1;
    static final int HEADER_BYTES = 64;
    static final int MAX_WIDTH = 1920;
    static final int MAX_HEIGHT = 1600;
    static final long FILE_BYTES = HEADER_BYTES + (long) MAX_WIDTH * MAX_HEIGHT * 4L;

    private final RandomAccessFile file;
    private final FileChannel channel;
    private final ByteBuffer mapped;
    private long sequence;
    private boolean closed;

    AndroidWindowFrameStore(File frameFile) throws IOException {
        File parent = frameFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Impossible de créer le dossier des fenêtres Android.");
        }
        file = new RandomAccessFile(frameFile, "rw");
        file.setLength(FILE_BYTES);
        channel = file.getChannel();
        mapped = channel.map(FileChannel.MapMode.READ_WRITE, 0, FILE_BYTES)
                .order(ByteOrder.LITTLE_ENDIAN);
        mapped.putInt(0, MAGIC);
        mapped.putInt(4, VERSION);
        mapped.putLong(8, 0L);
        mapped.putInt(16, 0);
        mapped.putInt(20, 0);
        mapped.putInt(24, 0);
        mapped.putInt(28, 0);
    }

    synchronized void write(AndroidWindowSurface.Frame frame) throws IOException {
        if (closed) return;
        int width = frame.width;
        int height = frame.height;
        if (width < 1 || height < 1 || width > MAX_WIDTH || height > MAX_HEIGHT) {
            throw new IOException("Trame Android trop grande pour la fenêtre Windows.");
        }

        ByteBuffer source = frame.pixels();
        int sourceStride = frame.rowStride;
        int pixelStride = frame.pixelStride;
        if (pixelStride < 4 || sourceStride < width * pixelStride
                || source.limit() < (long) (height - 1) * sourceStride
                    + (long) (width - 1) * pixelStride + 4L) {
            throw new IOException("Trame Android RGBA mal formée.");
        }

        long writing = (sequence += 1);
        if ((writing & 1L) == 0) writing = (sequence += 1);
        mapped.putLong(8, writing);
        releaseFence();

        int targetStride = width * 4;
        for (int y = 0; y < height; y++) {
            int from = y * sourceStride;
            int to = HEADER_BYTES + y * targetStride;
            for (int x = 0; x < width; x++) {
                int pixel = from + x * pixelStride;
                // Win32 BI_RGB 32-bit DIB uses BGRA byte order; Android supplies RGBA.
                mapped.put(to++, source.get(pixel + 2));
                mapped.put(to++, source.get(pixel + 1));
                mapped.put(to++, source.get(pixel));
                mapped.put(to++, (byte) 0xFF);
            }
        }

        mapped.putInt(16, width);
        mapped.putInt(20, height);
        mapped.putInt(24, targetStride);
        releaseFence();
        long complete = writing + 1;
        mapped.putLong(8, complete);
        sequence = complete;
    }

    /**
     * Java 9 memory fences are reflected so the APK keeps API 26 compatibility.
     * Older ART versions still publish the mapped writes in program order on the
     * supported ARM64 target; modern ART gets an explicit release fence.
     */
    private static void releaseFence() {
        try {
            Class<?> type = Class.forName("java.lang.invoke.VarHandle");
            type.getMethod("releaseFence").invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // API 26-32: mapped-buffer writes are sequential on the ARM64 producer.
        }
    }

    synchronized void status(int code) {
        if (!closed) mapped.putInt(28, code);
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        try { channel.close(); } catch (IOException ignored) { }
        try { file.close(); } catch (IOException ignored) { }
    }
}
