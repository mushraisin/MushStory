package dev.mce.runtime.play;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class SeenLandTest {
    @Test
    void keepsEveryChunkOnBothSidesOfZero() {
        SeenLand l = new SeenLand();
        for (int x = -70; x < 40; x += 3) for (int z = -33; z < 65; z += 2) assertTrue(l.add(x, z));
        assertFalse(l.add(-70, -33));
        SeenLand back = SeenLand.of(JsonParser.parseString(l.save().toString()));
        assertEquals(l.count(), back.count());
        assertArrayEquals(l.edges(), back.edges());
        assertEquals(-70 * 16, back.edges()[0]);
        for (int x = -71; x < 42; x++)
            for (int z = -34; z < 66; z++) assertEquals(l.has(ChunkPos.asLong(x, z)), back.has(ChunkPos.asLong(x, z)));
    }

    @Test
    void readsTheListItWasKeptInBefore() {
        JsonArray old = new JsonArray();
        old.add(ChunkPos.asLong(-1, 5));
        old.add(ChunkPos.asLong(40, -9));
        SeenLand l = SeenLand.of(old);
        assertEquals(2, l.count());
        assertTrue(l.has(ChunkPos.asLong(-1, 5)) && l.has(ChunkPos.asLong(40, -9)));
        assertFalse(l.has(ChunkPos.asLong(0, 5)));
    }
}
