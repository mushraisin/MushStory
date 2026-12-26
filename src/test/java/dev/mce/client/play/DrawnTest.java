package dev.mce.client.play;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.client.play.Drawn.P;
import dev.mce.data.model.Riddle.Rune.Shape;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class DrawnTest {
    /** As a hand draws it: shaky, smaller, elsewhere, stretched, the other way round. */
    private static List<P> byHand(Shape s, int seed) {
        Random r = new Random(seed);
        List<P> out = new ArrayList<>();
        double wide = 0.5 + r.nextDouble() * 0.1, tall = 0.5 + r.nextDouble() * 0.1;
        for (P p : Drawn.even(Drawn.of(s), 80))
            out.add(new P(
                    0.2 + p.x() * wide + (r.nextDouble() - 0.5) * 0.025,
                    0.1 + p.y() * tall + (r.nextDouble() - 0.5) * 0.025));
        if (seed % 2 == 0) Collections.reverse(out);
        return out;
    }

    @Test
    void aSignIsKnownAndNotTakenForAnother() {
        for (Shape s : Shape.values())
            for (int seed = 0; seed < 6; seed++)
                for (Shape other : Shape.values())
                    assertEquals(
                            s == other,
                            Drawn.same(byHand(s, seed), Drawn.of(other), true),
                            s + " as " + other + " " + Drawn.apart(byHand(s, seed), Drawn.of(other)));
    }

    @Test
    void aScribbleIsNoSign() {
        List<P> line = List.of(new P(0.1, 0.1), new P(0.9, 0.2), new P(0.15, 0.3), new P(0.8, 0.9), new P(0.1, 0.95));
        for (Shape s : Shape.values()) assertFalse(Drawn.same(line, Drawn.of(s), true), s.id);
        assertTrue(Drawn.apart(line, line) < 0.001);
    }
}
