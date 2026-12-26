package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MapLayoutTest {
    @Test
    void whatComesLaterIsFurtherRightEvenInACircle() {
        var m = new MapLayout(
                5,
                List.of(
                        new MapLayout.Arrow(0, 1, true),
                        new MapLayout.Arrow(1, 2, true),
                        new MapLayout.Arrow(2, 0, false), // back to the start
                        new MapLayout.Arrow(3, 2, true)));
        assertTrue(m.column[0] < m.column[1] && m.column[1] < m.column[2]);
        assertEquals(m.column[2] - 1, m.column[3], "a beginning stands next to what it leads to");
        assertTrue(m.row[4] > m.row[0], "what is tied to nothing goes below");
    }

    @Test
    void noTwoBoxesShareAPlace() {
        Random r = new Random(4);
        for (int round = 0; round < 40; round++) {
            int n = 2 + r.nextInt(30);
            List<MapLayout.Arrow> a = new ArrayList<>();
            for (int i = 0; i < n * 3 / 2; i++) {
                int from = r.nextInt(n), to = r.nextInt(n);
                if (from != to) a.add(new MapLayout.Arrow(from, to, r.nextBoolean()));
            }
            var m = new MapLayout(n, a);
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < n; i++) assertTrue(seen.add(m.row[i] * 1000 + m.column[i]), "round " + round);
        }
    }
}
