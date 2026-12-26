package dev.mce.client.look;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A film that plays over and over (D71). The game has no video decoder and none is shipped: the file is an
 * AVI whose frames are JPEG pictures, which the game can read. The editor makes one from any video.
 */
public final class Clip implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Look");
    private static final int AHEAD = 3;

    private record Frame(long number, Raster.Pixels pixels) {}

    /** What is in the file. */
    record Index(double fps, List<long[]> frames) {}

    private final RandomAccessFile file;
    private final Index index;
    private final BlockingQueue<Frame> ready = new ArrayBlockingQueue<>(AHEAD);
    private final Thread reader;
    private volatile boolean closed;
    private volatile long wanted;
    private long start = -1, shown = -1;

    public Clip(Path path) throws IOException {
        file = new RandomAccessFile(path.toFile(), "r");
        try {
            index = index(file);
            if (index.frames.isEmpty()) throw new IOException("no pictures in " + path.getFileName());
        } catch (IOException | RuntimeException e) {
            file.close();
            throw e instanceof IOException io ? io : new IOException(e);
        }
        reader = new Thread(this::read, "mce-clip");
        reader.setDaemon(true);
        reader.start();
    }

    static Index index(RandomAccessFile f) throws IOException {
        double[] fps = {25};
        List<long[]> frames = new ArrayList<>();
        walk(f, 0, f.length(), fps, frames);
        return new Index(fps[0], frames);
    }

    private static void walk(RandomAccessFile f, long at, long end, double[] fps, List<long[]> frames)
            throws IOException {
        byte[] head = new byte[8];
        while (at + 8 <= end) {
            f.seek(at);
            f.readFully(head);
            String name = new String(head, 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
            long size = little(head, 4), body = at + 8;
            if (name.equals("RIFF") || name.equals("LIST")) {
                walk(f, body + 4, Math.min(end, body + size), fps, frames);
            } else if (name.equals("avih") && size >= 4) {
                byte[] b = new byte[4];
                f.readFully(b);
                long micros = little(b, 0);
                if (micros > 0) fps[0] = Math.clamp(1e6 / micros, 1, 120);
            } else if (name.endsWith("dc") && size > 0 && body + size <= end) {
                frames.add(new long[] {body, size});
            }
            at = body + size + (size & 1);
        }
    }

    private static long little(byte[] b, int i) {
        return b[i] & 0xFFL | (b[i + 1] & 0xFFL) << 8 | (b[i + 2] & 0xFFL) << 16 | (b[i + 3] & 0xFFL) << 24;
    }

    private void read() {
        long next = 0;
        byte[] b = new byte[0];
        try {
            while (!closed) {
                next = Math.max(next, wanted); // a slow computer leaves some out
                long[] at = index.frames.get((int) (next % index.frames.size()));
                if (b.length < at[1]) b = new byte[(int) at[1] * 5 / 4];
                file.seek(at[0]);
                file.readFully(b, 0, (int) at[1]);
                Frame f = new Frame(next++, Raster.decode(b, (int) at[1]));
                boolean taken = false;
                while (!closed && !taken) taken = ready.offer(f, 100, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (!taken) f.pixels.free();
            }
        } catch (EOFException e) {
            LOGGER.warn("The film is cut off");
        } catch (IOException e) {
            LOGGER.warn("The film cannot be shown further: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            for (Frame f; (f = ready.poll()) != null; ) f.pixels.free();
            try {
                file.close();
            } catch (IOException e) {
                LOGGER.debug("close", e);
            }
        }
    }

    /** Puts the picture of this moment into {@code to}; false while there is none yet. */
    public boolean show(Raster to) {
        long now = System.nanoTime();
        if (start < 0) start = now;
        long due = (long) ((now - start) / 1e9 * index.fps);
        wanted = due;
        Frame best = null;
        for (Frame f; (f = ready.peek()) != null && (f.number <= due || shown < 0 && best == null); ) {
            ready.poll();
            if (best != null) best.pixels.free();
            best = f;
        }
        if (best != null) {
            to.upload(best.pixels, true);
            best.pixels.free();
            shown = best.number;
        }
        return shown >= 0;
    }

    public double seconds() {
        return index.frames.size() / index.fps;
    }

    @Override
    public void close() {
        closed = true;
    }
}
