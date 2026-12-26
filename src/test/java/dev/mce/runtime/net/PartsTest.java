package dev.mce.runtime.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.Test;

/** Large payloads in parts (D39). */
class PartsTest {
    private static AnimPayloads.Table table(int bytes) {
        byte[] data = new byte[bytes];
        new Random(1).nextBytes(data);
        return new AnimPayloads.Table(data);
    }

    private static Optional<CustomPacketPayload> join(Parts to, List<CustomPacketPayload> parts) {
        Optional<CustomPacketPayload> last = Optional.empty();
        for (CustomPacketPayload p : parts) {
            assertTrue(last.isEmpty(), "ready before the last part");
            last = to.join((Parts.Part) p, RegistryAccess.EMPTY);
        }
        return last;
    }

    @Test
    void aSmallOneGoesAsItIs() {
        var small = table(1000);
        assertSame(small, Parts.of(small, RegistryAccess.EMPTY).get(0));
    }

    @Test
    void aLargeOneComesWhole() {
        var large = table(3_000_000); // three times what one packet could carry before
        var parts = Parts.of(large, RegistryAccess.EMPTY);
        assertEquals(62, parts.size());
        Parts to = new Parts();
        var got = (AnimPayloads.Table) join(to, parts).orElseThrow();
        assertArrayEquals(large.json(), got.json());
        assertTrue(join(to, parts.subList(5, 62)).isEmpty(), "no beginning, no payload");
        assertTrue(join(to, parts).isPresent(), "the next one is fine again");
    }
}
