package dev.mce.client.selftest;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;

/** Waits until the server has done all it was told and the world is drawn, at most 20 seconds. */
final class Settle {
    private final AtomicBoolean done = new AtomicBoolean();
    private int left;

    void begin(Minecraft mc) {
        done.set(false);
        left = 400;
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(() -> server.execute(() -> done.set(true)));
    }

    boolean on() {
        return left > 0;
    }

    /** Called once a tick; true while it has to be waited for. */
    boolean waits(Minecraft mc) {
        if (left == 0) return false;
        left--;
        if (done.get() && left < 385 && mc.levelRenderer.hasRenderedAllSections()) left = 0;
        return left > 0;
    }
}
