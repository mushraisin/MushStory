package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.Easing;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FacePlaceTest {
    private static final Box EYE = new Box(1, 4, 2, 2);

    private static AnimDef.Key key(int t, Map<Feature, V3> pos, Map<Feature, V3> size) {
        return new AnimDef.Key(t, Easing.LINEAR, Map.of(), Map.of(), Map.of(), pos, size);
    }

    private static BodyPose at(double time, float weight, AnimDef.Key... keys) {
        BodyPose p = new BodyPose();
        p.add(new AnimDef(20, false, true, 0, List.of(keys), List.of()), time, weight);
        return p;
    }

    @Test
    void nothingMovesWithoutKeys() {
        assertTrue(FacePlace.of(new BodyPose(), Feature.RIGHT_EYE, EYE).same());
    }

    @Test
    void theRightOfTheCharacterIsOurLeft() {
        BodyPose p = at(0, 1, key(0, Map.of(Feature.RIGHT_EYE, new V3(1, 0.5, 0)), Map.of()));
        assertTrue(p.hasFace());
        assertArrayEquals(
                new float[] {0, 3.5f}, FacePlace.of(p, Feature.RIGHT_EYE, EYE).to(1, 4), 1e-4f);
        assertTrue(FacePlace.of(p, Feature.LEFT_EYE, EYE).same());
    }

    @Test
    void growsAndTurnsAroundItsMiddle() {
        BodyPose p = at(0, 1, key(0, Map.of(Feature.MOUTH, new V3(0, 0, 90)), Map.of(Feature.MOUTH, new V3(2, 1, 1))));
        FacePlace place = FacePlace.of(p, Feature.MOUTH, EYE);
        assertArrayEquals(new float[] {2, 5}, place.to(2, 5), 1e-4f);
        assertArrayEquals(new float[] {2, 7}, place.to(3, 5), 1e-4f, "twice as far, a quarter turn clockwise");
        assertArrayEquals(new float[] {2, 0}, place.from(2, 7), 1e-4f, "turned back, the size stays");
    }

    @Test
    void sizesFadeInFromHowTheSkinHasThem() {
        AnimDef.Key small = key(0, Map.of(), Map.of(Feature.LOOK, new V3(0.5, 0.5, 1)));
        assertEquals(0.75f, at(0, 0.5f, small).faceSize(Feature.LOOK).x, 1e-4f);
        AnimDef.Key big = key(10, Map.of(), Map.of(Feature.LOOK, new V3(1.5, 0.5, 1)));
        assertEquals(1, at(5, 1, small, big).faceSize(Feature.LOOK).x, 1e-4f);
    }

    @Test
    void aMirrorChangesTheSides() {
        AnimDef def = new AnimDef(
                20, false, true, 0, List.of(key(0, Map.of(Feature.RIGHT_BROW, new V3(1, 2, 15)), Map.of())), List.of());
        AnimDef seen = AnimVariants.of(def, AnimDef.Part.FACE, true, Optional.empty());
        assertEquals(
                Map.of(Feature.LEFT_BROW, new V3(-1, 2, -15)),
                seen.keys().get(0).facePos());
    }
}
