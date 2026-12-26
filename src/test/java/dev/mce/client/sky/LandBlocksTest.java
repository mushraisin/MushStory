package dev.mce.client.sky;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** What stands on the land in the sky (D188). */
class LandBlocksTest {
    /** One kind of ground everywhere. */
    private static LandBlocks.Map all(int kind, int height, int town) {
        int[] dots = new int[64 * 32];
        Arrays.fill(dots, 255 << 24 | town << 16 | height << 8 | kind << 4);
        return new LandBlocks.Map(dots, 64, 32);
    }

    private static long count(LandBlocks b, java.util.function.IntPredicate p) {
        return Arrays.stream(b.dots()).limit(b.dots().length / 2).filter(p).count();
    }

    @Test
    void nothingStandsOnWater() {
        LandBlocks b = LandBlocks.of(all(1, 200, 0), 40, 1);
        assertEquals(b.wide() * b.tall(), b.dots().length);
        for (int i = 0; i < b.dots().length / 2; i++) {
            int d = b.dots()[i];
            assertTrue((d >> 4 & 15) == 1 && (d >> 8 & 255) == 0, "water lies flat");
            assertTrue(d >>> 24 == 0 || (d >> 16 & 7) == LandBlocks.SHIP, "only ships");
        }
    }

    @Test
    void aTownHasHousesAndAForestHasTrees() {
        LandBlocks town = LandBlocks.of(all(4, 100, 255), 60, 1), forest = LandBlocks.of(all(6, 100, 0), 60, 1);
        assertTrue(count(town, d -> d >>> 24 >= 7) > town.dots().length / 10, "houses");
        assertTrue(count(town, d -> (d >> 16 & 7) == LandBlocks.TALL) > 0, "tall houses");
        assertTrue(count(forest, d -> d >>> 24 > 0) > forest.dots().length / 6, "trees");
        assertEquals(0, count(forest, d -> (d >> 16 & 7) != 0), "no houses in a forest");
    }

    @Test
    void platesArePartedByGaps() {
        LandBlocks b = LandBlocks.of(all(9, 100, 0), 80, 1);
        int[] below = Arrays.copyOfRange(b.dots(), b.dots().length / 2, b.dots().length);
        long near = Arrays.stream(below).filter(d -> (d & 255) < 2 * LandBlocks.FINE).count();
        assertTrue(near > below.length / 12 && near < below.length / 2, near + " of " + below.length);
        assertTrue(Arrays.stream(below).map(d -> d >> 8 & 255).distinct().count() > 1, "they do not sink alike");
        assertTrue(Arrays.stream(below).allMatch(d -> (d >> 16 & 255) > 200), "nothing takes the light on flat ground");
    }

    @Test
    void aTownNeverLiesOverAnEdge() {
        for (double r = 1; r < 700; r += 13.7) assertEquals(0, LandBlocks.half(r) % LandBlocks.LOT, "radius " + r);
    }

    @Test
    void itIsTheSameEveryTime() {
        LandBlocks.Map map = all(5, 120, 90);
        assertArrayEquals(LandBlocks.of(map, 50, 1).dots(), LandBlocks.of(map, 50, 1).dots());
    }

    @Test
    void diceAreEven() {
        int[] tenth = new int[10];
        for (int i = 0; i < 20000; i++) {
            double q = LandBlocks.dice(i * 7919, i % 9);
            assertTrue(q >= 0 && q < 1, "" + q);
            tenth[(int) (q * 10)]++;
        }
        for (int n : tenth) assertEquals(2000, n, 250, Arrays.toString(tenth));
    }
}
