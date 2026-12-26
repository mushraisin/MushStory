package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Easing;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A pose is got into once, lived in after that, and left the same way (D149). */
class PoseWayTest {
    private static AnimDef.Key key(int t, double head) {
        return new AnimDef.Key(
                t, Easing.LINEAR, Map.of(AnimDef.Bone.HEAD, new V3(head, 0, 0)), Map.of(), Map.of(), Map.of(), Map.of());
    }

    /** 10 ticks down, then a round of 20 with the head going from 40 to 50 and back. */
    private static final AnimDef SITS = new AnimDef(
            30, true, false, 4, List.of(key(0, 0), key(10, 40), key(20, 50), key(30, 40)), List.of(), List.of(), 0, 10, java.util.Optional.empty());

    @Test
    void theWayInIsShownOnce() {
        assertEquals(5, SITS.at(5, true));
        assertEquals(29, SITS.at(29, true));
        assertEquals(10, SITS.at(30, true), "after the end it is in the pose, not standing again");
        assertEquals(15, SITS.at(75, true));
        assertEquals(20, SITS.round());
    }

    @Test
    void whoIsInItAlreadyDoesNotGetIntoItAgain() {
        assertEquals(10, Play.inside(SITS, 100).time(100));
        assertEquals(5, new Play(SITS, 100, true, 1).time(105));
    }

    @Test
    void theWayOutIsTheWayInBackwards() {
        AnimDef out = SITS.out();
        assertEquals(10, out.length());
        assertFalse(out.loop());
        assertEquals(List.of(0, 10), out.keys().stream().map(AnimDef.Key::t).toList());
        assertEquals(40, out.keys().get(0).rot().get(AnimDef.Bone.HEAD).x());
        assertEquals(0, out.keys().get(1).rot().get(AnimDef.Bone.HEAD).x());
        assertNull(new AnimDef(20, true, false, 4, List.of(key(0, 0)), List.of()).out());
    }

    @Test
    void aStopGetsThemUp() {
        PlayList list = new PlayList();
        list.start(new Play(SITS, 0, true, 1));
        list.start(new Play(PlayList.NOTHING, 100, false, 1));
        assertEquals(10, list.last().def().length(), "the way out");
        assertEquals(PlayList.OUT, list.last().speed());

        PlayList early = new PlayList();
        early.start(new Play(SITS, 0, true, 1));
        early.start(new Play(PlayList.NOTHING, 4, false, 1));
        assertTrue(early.last().def().keys().isEmpty(), "they have not sat down yet: it only fades");
    }
}
