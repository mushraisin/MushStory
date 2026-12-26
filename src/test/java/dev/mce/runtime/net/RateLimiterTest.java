package dev.mce.runtime.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class RateLimiterTest {
    @Test
    void burstThenRefill() {
        RateLimiter l = new RateLimiter(20);
        UUID p = UUID.randomUUID();
        int allowed = 0;
        for (int i = 0; i < 100; i++) if (l.allow(p, 0)) allowed++;
        assertEquals(20, allowed, "a burst is capped at one second of tokens");
        assertFalse(l.allow(p, 10_000_000L), "10 ms refills a fifth of a token only");
        assertTrue(l.allow(p, 50_000_000L), "50 ms refills one token");
        assertTrue(l.allow(UUID.randomUUID(), 0), "players have separate buckets");
    }

    @Test
    void handshakeExplainsMismatch() {
        Handshake h = new Handshake("1.2.0");
        assertNull(h.check(new Handshake.Reply(MceNetwork.PROTOCOL, "1.2.0")));
        assertNotNull(h.check(new Handshake.Reply("0", "0.1.0")));
    }
}
