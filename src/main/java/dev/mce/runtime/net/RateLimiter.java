package dev.mce.runtime.net;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * Drops client payloads above {@code perSecond} per player (token bucket, M8). A normal player
 * sends a few per second at most; a spamming client must not make the server do work per packet.
 */
final class RateLimiter {
    private final int perSecond;
    private final Map<UUID, long[]> buckets = new WeakHashMap<>();

    RateLimiter(int perSecond) {
        this.perSecond = perSecond;
    }

    boolean allow(ServerPlayer player) {
        return allow(player.getUUID(), System.nanoTime());
    }

    /** bucket = {tokens * 1000, last refill nanos}. */
    synchronized boolean allow(UUID player, long now) {
        long[] b = buckets.computeIfAbsent(player, k -> new long[] {perSecond * 1000L, now});
        long refill = (now - b[1]) * perSecond / 1_000_000L; // milli-tokens
        if (refill > 0) {
            b[0] = Math.min(perSecond * 1000L, b[0] + refill);
            b[1] = now;
        }
        if (b[0] < 1000) return false;
        b[0] -= 1000;
        return true;
    }
}
