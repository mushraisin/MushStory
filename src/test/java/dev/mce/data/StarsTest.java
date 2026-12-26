package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Stars;
import java.util.HashSet;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class StarsTest {
    @Test
    void readyOnesAreWhole() {
        for (String n : Stars.NAMES) {
            Stars s = Stars.parse(n);
            assertNotNull(s, n);
            assertEquals(s.stars().size(), new HashSet<>(s.stars()).size(), n);
            assertEquals(s, Stars.parse(s.written()), n);
            var joined = new HashSet<Integer>();
            s.lines().forEach(l -> {
                joined.add(l.a());
                joined.add(l.b());
            });
            assertEquals(s.stars().size(), joined.size(), n);
        }
    }

    @Test
    void wrongOnesAreRefused() {
        for (String bad : new String[] {"", "dragon", "1", "1,2|0-1", "17,3", "1,1 2,2|0-0", "1,-1", "1,1|0-1|2"})
            assertNull(Stars.parse(bad), bad);
    }

    @Test
    void starsLightUpOneByOne() {
        Stars s = Stars.parse("sword");
        assertEquals(0, s.lit(0));
        assertEquals(1, s.lit(1));
        assertEquals(s.stars().size(), s.lit(100));
        int was = 0;
        for (int i = 0; i <= 100; i++) {
            assertTrue(s.lit(i) - was <= 1 && s.lit(i) >= was);
            was = s.lit(i);
        }
        assertEquals(Stars.usual(ResourceLocation.parse("a:b")), Stars.usual(ResourceLocation.parse("a:b")));
    }
}
