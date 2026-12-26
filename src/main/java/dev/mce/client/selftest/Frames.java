package dev.mce.client.selftest;

import dev.mce.client.ui.Bounds;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** How long the frames take and how much memory they ask for, between two steps of a script (D40). */
final class Frames {
    private static final int MOST = 60_000;

    private final long[] times = new long[MOST];
    private int count = -1;
    private long start, bytes, began, sent;

    Frames() {
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> start = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> {
            if (count >= 0 && count < MOST) times[count++] = System.nanoTime() - start;
        });
    }

    /** Starts to count, without a limit of frames so that nothing waits. */
    void begin() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);
        count = 0;
        bytes = allocated();
        sent = Bounds.sent;
        began = System.nanoTime();
    }

    String end() {
        int n = Math.max(1, count);
        count = -1;
        long[] t = Arrays.copyOf(times, n);
        Arrays.sort(t);
        double ms = Arrays.stream(t).average().orElse(0) / 1e6, seconds = (System.nanoTime() - began) / 1e9;
        return String.format(
                java.util.Locale.ROOT,
                "frames %d, %.0f/s, average %.2f ms, median %.2f ms, 99%% under %.2f ms, longest %.1f ms, %d KB a frame, sent %d",
                n,
                n / seconds,
                ms,
                t[n / 2] / 1e6,
                t[(int) (n * 0.99)] / 1e6,
                t[n - 1] / 1e6,
                (allocated() - bytes) / n / 1024,
                (Bounds.sent - sent) / n);
    }

    private static long allocated() {
        return ((ThreadMXBean) ManagementFactory.getThreadMXBean())
                .getThreadAllocatedBytes(Thread.currentThread().threadId());
    }
}
