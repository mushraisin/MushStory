package dev.mce.runtime.dialogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Enums.TalkView;
import dev.mce.data.model.V3;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TalkShotsTest {
    private static final V3 ME = new V3(0, 1.6, 0), THEM = new V3(0, 1.6, 3);

    @Test
    void showsBothThenShouldersAndFaces() {
        TalkShots s = new TalkShots();
        Optional<String> a = Optional.of("a:a"), b = Optional.of("a:b");
        assertEquals(Optional.of(TalkView.BOTH), s.line(a));
        assertEquals(Optional.of(TalkView.FACE), s.line(a));
        assertEquals(Optional.of(TalkView.SHOULDER), s.line(b));
        assertEquals(Optional.empty(), s.line(Optional.empty()));
        s.told();
        assertEquals(Optional.empty(), s.line(a));
        assertEquals(Optional.of(TalkView.FACE), s.line(a));
    }

    @Test
    void theCameraStandsWhereTheViewSays() {
        TalkShots.Shot face = TalkShots.of(TalkView.FACE, ME, THEM, 1, 0);
        assertTrue(face.from().z() < 1.5 && face.from().z() > 0.5, "between them: " + face);
        assertTrue(TalkShots.of(TalkView.SHOULDER, ME, THEM, 1, 0).from().z() < -1);
        assertTrue(TalkShots.of(TalkView.ME, ME, THEM, 1, 0).from().z() > 1.5);
        for (int side : new int[] {1, -1})
            assertEquals(
                    -side,
                    Math.signum(TalkShots.of(TalkView.BOTH, ME, THEM, side, 0)
                            .from()
                            .x()));
    }

    @Test
    void somebodyRightHereIsNoTrouble() {
        for (TalkView v : TalkView.values()) {
            TalkShots.Shot s = TalkShots.of(v, ME, ME, 1, 100);
            assertTrue(Double.isFinite(s.from().x()) && Double.isFinite(s.from().z()), v + " " + s);
        }
    }
}
