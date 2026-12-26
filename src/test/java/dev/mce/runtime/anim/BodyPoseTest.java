package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Easing;
import dev.mce.data.model.V3;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class BodyPoseTest {
    private static AnimDef pose(Map<Bone, V3> rot, Map<Bone, V3> pos) {
        return new AnimDef(
                20, false, true, 0, List.of(new AnimDef.Key(0, Easing.LINEAR, rot, pos, Map.of())), List.of());
    }

    private static void near(double x, double y, double z, Vector3f v) {
        assertEquals(x, v.x, 1e-3, v.toString());
        assertEquals(y, v.y, 1e-3, v.toString());
        assertEquals(z, v.z, 1e-3, v.toString());
    }

    @Test
    void bonesNobodyMentionsStayVanilla() {
        BodyPose p = new BodyPose();
        p.add(pose(Map.of(Bone.RIGHT_ARM, new V3(-90, 0, 0)), Map.of()), 0, 1);
        Vector3f at = new Vector3f(5, 2, 0), turn = new Vector3f(0.4f, 0.1f, 0.2f);
        p.place(Bone.LEFT_ARM, at, turn);
        near(5, 2, 0, at);
        near(0.4, 0.1, 0.2, turn);
        p.place(Bone.RIGHT_ARM, at, turn);
        near(-Math.PI / 2, 0, 0, turn);
    }

    @Test
    void halfWeightIsHalfWayFromVanilla() {
        BodyPose p = new BodyPose();
        p.add(pose(Map.of(Bone.RIGHT_ARM, new V3(90, 0, 0)), Map.of()), 0, 0.5f);
        Vector3f turn = new Vector3f(0, 0, 1);
        p.rotation(Bone.RIGHT_ARM, turn);
        near(Math.PI / 4, 0, 0.5, turn);
    }

    @Test
    void theHeadAddsToWhereItLooks() {
        BodyPose p = new BodyPose();
        p.add(pose(Map.of(Bone.HEAD, new V3(10, 0, 0)), Map.of()), 0, 1);
        Vector3f turn = new Vector3f((float) Math.toRadians(20), 0, 0);
        p.rotation(Bone.HEAD, turn);
        near(Math.toRadians(30), 0, 0, turn);
    }

    @Test
    void theSpineCarriesTheShouldersButNotTheBody() {
        BodyPose p = new BodyPose();
        p.add(pose(Map.of(Bone.CHEST, new V3(90, 0, 0)), Map.of()), 0, 1);
        Vector3f neck = new Vector3f(0, 0, 0);
        p.position(Bone.HEAD, neck);
        near(0, 6, -6, neck); // around the middle of the body, six pixels down and six ahead
        Vector3f body = new Vector3f(0, 0, 0), turn = new Vector3f();
        p.place(Bone.BODY, body, turn);
        near(0, 0, 0, body);
        near(0, 0, 0, turn);
        assertTrue(p.bend(Bone.CHEST) != null && p.bend(Bone.LEFT_SHIN) == null);
    }

    @Test
    void facesFadeWithTheirAnimation() {
        var key = new AnimDef.Key(0, Easing.LINEAR, Map.of(), Map.of(), Map.of(AnimDef.Face.MOUTH, new V3(1, -0.5, 0)));
        BodyPose p = new BodyPose();
        p.add(new AnimDef(20, false, true, 0, List.of(key), List.of()), 0, 0.5f);
        near(0.5, -0.25, 0, p.face(AnimDef.Face.MOUTH));
        assertTrue(p.hasFace());
    }

    @Test
    void bendingTheBodyCarriesTheHeadForward() {
        BodyPose p = new BodyPose();
        p.add(pose(Map.of(Bone.BODY, new V3(90, 0, 0)), Map.of()), 0, 1);
        Vector3f neck = new Vector3f(0, 0, 0);
        p.position(Bone.HEAD, neck);
        near(0, 12, -12, neck); // waist height, twelve pixels in front
        Vector3f hip = new Vector3f(1.9f, 12, 0);
        p.position(Bone.LEFT_LEG, hip);
        near(1.9, 12, 0, hip);
    }

    @Test
    void eyesOfAStillBodyLookWhereTheHeadLooks() {
        HeadView v = HeadView.of(new BodyPose(), 25, -40);
        assertEquals(25, v.pitch(), 1e-2);
        assertEquals(-40, v.yaw(), 1e-2);
        assertEquals(0, v.roll(), 1e-2);
        assertEquals(1.62, HeadView.of(new BodyPose(), 0, 0).up(), 1e-3);
    }

    @Test
    void eyesOfALyingBodyLookAtTheSky() {
        BodyPose p = new BodyPose();
        p.add(pose(Map.of(Bone.ROOT, new V3(-80, 0, 0)), Map.of()), 0, 1);
        HeadView v = HeadView.of(p, 0, 0);
        assertEquals(-80, v.pitch(), 1e-2);
        assertTrue(v.up() < 0.5 && v.forward() < -1.2, v.toString());
        p = new BodyPose();
        p.add(pose(Map.of(Bone.HEAD, new V3(0, 0, 15)), Map.of()), 0, 1);
        assertEquals(15, Math.abs(HeadView.of(p, 0, 0).roll()), 1e-2);
    }

    @Test
    void playsFadeLoopAndEnd() {
        AnimDef d = new AnimDef(
                20,
                false,
                false,
                4,
                List.of(new AnimDef.Key(0, Easing.LINEAR, Map.of(), Map.of(), Map.of())),
                List.of());
        Play once = new Play(d, 100);
        assertEquals(0, once.weight(99));
        assertEquals(0.5, once.weight(102), 1e-6);
        assertEquals(1, once.weight(110), 1e-6);
        assertTrue(once.over(120) && once.weight(120) == 0);
        Play loop = new Play(d, 100, true, 2);
        assertEquals(10, loop.time(115), 1e-6);
        assertEquals(1, loop.weight(5000), 1e-6);
    }

    @Test
    void builtInAnimationsDecode() throws IOException {
        try (var files = Files.list(Path.of("src/main/resources/data/mce/mce/animations"))) {
            for (Path f : files.toList()) {
                var json = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                json.remove("schemaVersion");
                AnimDef d =
                        AnimDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(e -> new AssertionError(f + ": " + e));
                int last = -1;
                for (AnimDef.Key k : d.keys()) {
                    assertTrue(k.t() > last && k.t() <= d.length(), f.toString());
                    last = k.t();
                }
            }
        }
    }

    @Test
    void leaningGoesOverTheFeet() {
        BodyPose p = new BodyPose();
        p.tip(10, 0);
        Vector3f foot = new Vector3f(0, 24, 0), head = new Vector3f(0, 0, 0);
        p.place(Bone.LEFT_LEG, foot, new Vector3f());
        p.place(Bone.HEAD, head, new Vector3f());
        near(0, 24, 0, foot);
        assertTrue(head.z < -3, "the head goes ahead: " + head);
    }
}
