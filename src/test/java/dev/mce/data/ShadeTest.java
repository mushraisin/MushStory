package dev.mce.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Shade;
import org.junit.jupiter.api.Test;

/** D272: of two pictures comes one thing, and its shadows are those pictures to the last point. */
class ShadeTest {
    private static void shadows(String front, String side) {
        boolean[][][] thing = Shade.thing(front, side);
        boolean[][] a = Shade.shown(front), b = side == null ? null : Shade.shown(side);
        for (int y = 0; y < Shade.SIZE; y++)
            for (int i = 0; i < Shade.SIZE; i++) {
                boolean fromFront = false, fromSide = false;
                for (int k = 0; k < Shade.SIZE; k++) {
                    fromFront |= thing[y][i][k];
                    fromSide |= thing[y][k][i];
                }
                assertEquals(a[y][i], fromFront, front + " with " + side + " at " + i + " " + y);
                if (b != null) assertEquals(b[y][i], fromSide, side + " beside " + front + " at " + i + " " + y);
            }
    }

    @Test
    void everyPairOfKnownPictures() {
        for (String a : Shade.known()) {
            shadows(a, null);
            for (String b : Shade.known()) shadows(a, b);
        }
    }

    @Test
    void knownPicturesStayAsTheyAreDrawn() {
        for (String a : Shade.known()) assertEquals(Shade.write(Shade.points(a)), Shade.write(Shade.shown(a)), a);
    }

    /** A small drawing with a hole between its parts is made as tall as the others, without an empty row. */
    @Test
    void anOwnDrawing() {
        boolean[][] p = new boolean[Shade.SIZE][Shade.SIZE];
        p[5][3] = p[5][4] = p[9][10] = true;
        String s = Shade.write(p);
        assertTrue(Shade.is(s));
        shadows(s, "cat");
        shadows("cat", s);
        assertFalse(Shade.is(Shade.write(new boolean[Shade.SIZE][Shade.SIZE])));
        assertFalse(Shade.is("nothing like that"));
    }
}
