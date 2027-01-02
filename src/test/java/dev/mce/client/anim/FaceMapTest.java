package dev.mce.client.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.FaceDef.Box;
import dev.mce.data.model.FaceDef.Colors;
import dev.mce.data.model.FaceDef.Marks;
import java.util.List;
import java.util.Optional;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class FaceMapTest {
    private static final int SKIN = 0xFF7FA0D0, WHITE = 0xFFF8F8F8, DARK = 0xFF402010, LIPS = 0xFF405080;

    private static int[][] plain(int size, int color) {
        int[][] f = new int[size][size];
        for (int[] line : f) java.util.Arrays.fill(line, color);
        return f;
    }

    private static void both(int[][] f, int y, int x, int color) {
        f[y][x] = color;
        f[y][f.length - 1 - x] = color;
    }

    private static FaceMap find(int[][] f, int[][] outer) {
        return FaceMap.of(FacePixels.of(f.length / 8, f, outer), Marks.NONE, Colors.NONE);
    }

    @Test
    void usualEyesAndMouth() {
        int[][] f = plain(8, SKIN);
        both(f, 4, 1, WHITE);
        both(f, 4, 2, DARK);
        both(f, 6, 3, LIPS);
        FaceMap m = find(f, plain(8, 0));
        assertEquals(2, m.eyes().size());
        assertEquals(new Box(1, 4, 2, 1), m.eyes().get(0).box());
        assertEquals(new Box(2, 4, 1, 1), m.eyes().get(0).pupil().orElseThrow());
        assertEquals(WHITE, m.eyes().get(0).white().color());
        assertEquals(SKIN, m.eyes().get(0).skin().color());
        assertEquals(new Box(3, 6, 2, 1), m.mouth().orElseThrow().box());
    }

    /** A mask over one half and one eye: nothing there may blink as if it were two eyes. */
    @Test
    void aFaceWithOneEyeStaysAsItIs() {
        int[][] f = plain(8, SKIN);
        for (int y = 5; y < 8; y++) for (int x = 0; x < 4; x++) f[y][x] = DARK;
        f[6][1] = f[6][2] = WHITE;
        f[6][5] = f[6][6] = WHITE;
        assertTrue(find(f, plain(8, 0)).eyes().isEmpty());
    }

    @Test
    void aWideMouth() {
        int[][] f = plain(8, SKIN);
        both(f, 3, 1, WHITE);
        both(f, 3, 2, DARK);
        both(f, 6, 2, LIPS);
        both(f, 6, 3, LIPS);
        assertEquals(
                new Box(2, 6, 4, 1), find(f, plain(8, 0)).mouth().orElseThrow().box());
    }

    @Test
    void eyesOfOneColourBlinkButDoNotLookAround() {
        int[][] f = plain(8, SKIN);
        both(f, 4, 2, DARK);
        both(f, 5, 2, DARK);
        FaceMap m = find(f, plain(8, 0));
        assertEquals(new Box(2, 4, 1, 2), m.eyes().get(0).box());
        assertTrue(m.eyes().get(0).pupil().isEmpty());
        assertTrue(m.mouth().isEmpty(), "a mouth nobody painted is not made up");
    }

    @Test
    void eyesPaintedOnTheOuterLayer() {
        int[][] f = plain(8, SKIN), outer = plain(8, 0);
        both(outer, 3, 1, WHITE);
        both(outer, 3, 2, DARK);
        FaceMap.Eye e = find(f, outer).eyes().get(0);
        assertEquals(3, e.box().y());
        assertTrue(e.outer());
        assertTrue(e.white().u() > 40, "taken from the outer layer");
        assertTrue(e.skin().u() < 16, "and the skin beside it from the inner one");
    }

    @Test
    void aFaceWithoutEyesIsLeftAlone() {
        FaceMap m = find(plain(8, SKIN), plain(8, 0));
        assertTrue(m.eyes().isEmpty() && m.brows().isEmpty() && m.mouth().isEmpty());
    }

    @Test
    void marksOfTheAuthorOnAnyFace() {
        int[][] f = plain(16, SKIN); // a skin of 128x128 with one eye of 3x4 of its pixels
        for (int y = 5; y < 9; y++) for (int x = 2; x < 5; x++) f[y][x] = WHITE;
        f[6][3] = f[7][3] = DARK;
        Marks marks = new Marks(
                Optional.of(List.of(new Box(1, 2.5f, 1.5f, 2))), Optional.empty(), Optional.empty(), Optional.empty());
        FaceMap m = FaceMap.of(FacePixels.of(2, f, plain(16, 0)), marks, Colors.NONE);
        assertEquals(1, m.eyes().size());
        assertEquals(new Box(1.5f, 3, 0.5f, 1), m.eyes().get(0).pupil().orElseThrow());
        assertEquals(SKIN, m.eyes().get(0).skin().color());
    }

    @Test
    void aMarkedMouthNobodyPainted() {
        Marks marks = new Marks(
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.of(List.of(new Box(3, 6, 2, 1))));
        FaceMap m = FaceMap.of(FacePixels.of(1, plain(8, SKIN), plain(8, 0)), marks, Colors.NONE);
        assertFalse(m.mouth().orElseThrow().drawn());
    }

    @Test
    void theMouthHasFewShapes() {
        assertTrue(FaceMouth.Shape.of(new Vector3f(0.1f, 0.2f, 1)).rests());
        assertEquals(new FaceMouth.Shape(1, 0, false), FaceMouth.Shape.of(new Vector3f(0.4f, 0, 0)));
        assertEquals(new FaceMouth.Shape(2, -1, false), FaceMouth.Shape.of(new Vector3f(1, -0.5f, 0)));
        assertTrue(FaceMouth.Shape.of(new Vector3f(0.4f, 0, 0.9f)).wide());
        assertEquals(0x808080, FaceMouth.mix(0, 0xFFFFFF, 0.5f));
    }

    @Test
    void aFringeOverOneEyeIsNoBrow() {
        int[][] f = plain(8, SKIN);
        both(f, 4, 1, WHITE);
        both(f, 4, 2, DARK);
        f[3][1] = f[3][2] = 0xFF2060A0;
        assertTrue(find(f, plain(8, 0)).brows().isEmpty());
        both(f, 3, 1, 0xFF2060A0);
        both(f, 3, 2, 0xFF2060A0);
        assertEquals(2, find(f, plain(8, 0)).brows().size());
    }

    @Test
    void browsMarkedOverHairAndSkinAreTheSame() {
        int[][] f = plain(8, SKIN);
        f[3][1] = f[3][2] = 0xFF2060A0;
        Box left = new Box(1, 3, 2, 1);
        Marks marks = new Marks(
                Optional.empty(), Optional.empty(), Optional.of(List.of(left, left.mirrored())), Optional.empty());
        FaceMap m = FaceMap.of(FacePixels.of(1, f, plain(8, 0)), marks, Colors.NONE);
        assertFalse(m.brows().get(0).own());
        assertFalse(m.brows().get(1).own());
    }

    @Test
    void anotherColourKeepsWhatIsDarker() {
        int[][] f = plain(8, SKIN);
        both(f, 4, 1, WHITE);
        both(f, 4, 2, DARK);
        Colors colors = new Colors(Optional.empty(), Optional.of(0x3060C0), Optional.empty(), Optional.empty());
        FaceMap.Eye e = FaceMap.of(FacePixels.of(1, f, plain(8, 0)), Marks.NONE, colors)
                .eyes()
                .get(0);
        assertEquals(List.of(new FaceMap.Tile(new Box(2, 4, 1, 1), 0x3060C0)), e.iris());
        assertTrue(e.paint().isEmpty(), "the white stays as it is");
    }
}
