package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Contact;
import dev.mce.data.model.Lean;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Grip;
import dev.mce.runtime.anim.Reach;
import dev.mce.runtime.anim.Touches;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Things in scenes: where they are, what they are tied to, hands that go to them (D35, D36). */
class ScenePropsTest {
    private static final double EPS = 1e-4;

    /** Somebody whose hand moves one block a tick; blocks are one high. */
    private static final PropPath.Ties TIES = new PropPath.Ties() {
        @Override
        public Optional<Place> body(String who, Optional<Contact> at, double time) {
            return Optional.of(new Place(new V3(time, at.isPresent() ? 1 : 0, 0), Place.turn(new V3(0, 90, 0))));
        }

        @Override
        public V3 top(V3 block) {
            return new V3(block.x(), block.y() + 1, block.z());
        }
    };

    private static SceneProps scene(String props, String tracks) {
        SceneDef def = SceneDef.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString(
                                "{\"duration\":100,\"props\":[" + props + "],\"tracks\":[" + tracks + "]}"))
                .getOrThrow();
        return new SceneTimeline(def, Map.of()).props();
    }

    private static String track(String id, String keys) {
        return "{\"type\":\"prop\",\"target\":\"" + id + "\",\"keys\":[" + keys + "]}";
    }

    private static void near(V3 want, V3 got) {
        assertEquals(want.x(), got.x(), EPS, () -> "x of " + got);
        assertEquals(want.y(), got.y(), EPS, () -> "y of " + got);
        assertEquals(want.z(), got.z(), EPS, () -> "z of " + got);
    }

    private static final String SWORD = "{\"id\":\"sword\",\"item\":\"minecraft:iron_sword\"}";

    @Test
    void itMovesBetweenKeysAndTurnsAllTheWayRound() {
        SceneProps s = scene(
                SWORD,
                track(
                        "sword",
                        "{\"t\":0,\"ease\":\"linear\"},{\"t\":40,\"pos\":[4,0,0],\"rot\":[0,720,0],\"scale\":3}"));
        PropPath.Seen a = s.at("sword", 10, TIES).orElseThrow();
        near(new V3(1, 0, 0), a.origin().pos());
        // a quarter of two turns is half a turn: forward points back
        near(new V3(0, 0, 0), a.origin().point(new V3(1, 0, 0)));
        assertEquals(1.5, a.scale().x(), EPS);
    }

    @Test
    void itFliesFromABlockIntoAHandThatMoves() {
        SceneProps s = scene(
                SWORD,
                track(
                        "sword",
                        "{\"t\":0,\"block\":[0,0,0],\"ease\":\"linear\"},{\"t\":20,\"on\":\"hero\",\"at\":\"right_hand\"}"));
        near(new V3(0, 1, 0), s.at("sword", 0, TIES).orElseThrow().origin().pos());
        PropPath.Seen half = s.at("sword", 10, TIES).orElseThrow();
        near(new V3(5, 1, 0), half.origin().pos()); // half way to where the hand is now, not where it will be
        assertEquals(0.5, half.held(), EPS);
        PropPath.Seen held = s.at("sword", 30, TIES).orElseThrow();
        near(new V3(30, 1, 0), held.origin().pos());
        assertEquals(90, held.origin().yaw(), 1e-3, "turned with the hand");
    }

    @Test
    void thingsRideOnThingsAndARingOfThemDoesNotHang() {
        String two = SWORD + ",{\"id\":\"cart\",\"entity\":\"minecraft:minecart\"}";
        SceneProps s = scene(
                two,
                track("cart", "{\"t\":0,\"pos\":[5,0,0],\"rot\":[0,90,0]}") + ","
                        + track("sword", "{\"t\":0,\"on\":\"cart\",\"pos\":[1,0,0]}"));
        near(new V3(5, 0, 1), s.at("sword", 0, TIES).orElseThrow().origin().pos());
        SceneProps ring = scene(
                two, track("cart", "{\"t\":0,\"on\":\"sword\"}") + "," + track("sword", "{\"t\":0,\"on\":\"cart\"}"));
        assertTrue(ring.at("sword", 0, TIES).isPresent());
    }

    @Test
    void aBridgeTurnsAroundItsHinge() {
        SceneProps s = scene(
                "{\"id\":\"bridge\",\"blocks\":{\"from\":[4,0,-1],\"to\":[6,0,1]},\"pivot\":[-1.5,0,0]}",
                track("bridge", "{\"t\":0,\"rot\":[-90,0,0]},{\"t\":10,\"hidden\":true}"));
        Place up = s.at("bridge", 0, TIES).orElseThrow().origin();
        near(new V3(3.5, 0, 0), up.point(new V3(-1.5, 0, 0))); // the hinge stays
        near(new V3(3.5, 3, 0), up.point(new V3(1.5, 0, 0))); // the far end is up
        assertFalse(s.at("bridge", 20, TIES).orElseThrow().visible());
    }

    @Test
    void aThingInAHandIsWhereThePalmIs() {
        for (float yaw : new float[] {0, 70, 200}) {
            var body = new Touches.Body(new V3(1, 0, 2), yaw, 0, 0, new BodyPose());
            Reach.to(body.pose(), true, new org.joml.Vector3f(-4, 4, -7), 1);
            Place hand = Grip.of(body, Contact.RIGHT_HAND);
            V3 palm = body.toScene(Reach.palm(body.pose(), true)), at = hand.pos();
            double gap = Math.hypot(Math.hypot(palm.x() - at.x(), palm.y() - at.y()), palm.z() - at.z());
            assertTrue(gap < 0.16, "gap " + gap);
        }
    }

    private static V3 palmAfter(float weight, float power) {
        var body = new Touches.Body(V3.ZERO, 0, 0, 0, new BodyPose());
        Reach.to(body.pose(), true, body.toModel(new V3(0.35, 1.1, 0.4)), 1); // it lies on a table already
        Lean lean = Lean.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString("{\"to\":\"sword\",\"power\":" + power + "}"))
                .getOrThrow();
        Touches.lean(lean, weight, Map.of("player", body), id -> Optional.of(new V3(0.45, 1.1, 0.1)));
        return body.toScene(Reach.palm(body.pose(), true));
    }

    @Test
    void theNearerTheCursorTheNearerTheHand() {
        double before = palmAfter(0, 1).z();
        assertEquals(0.4, before, 0.02);
        assertEquals(0.25, palmAfter(0.5f, 1).z(), 0.03);
        assertEquals(0.1, palmAfter(1, 1).z(), 0.03);
        assertTrue(palmAfter(1, -0.4f).z() > before + 0.08, "away from it");
    }

    @Test
    void theEditorReadsAMomentAsAKey() {
        SceneProps s = scene(
                SWORD,
                track(
                        "sword",
                        "{\"t\":0,\"ease\":\"linear\"},{\"t\":40,\"pos\":[4,0,0],\"rot\":[0,80,0],\"scale\":3},"
                                + "{\"t\":60,\"on\":\"player\",\"at\":\"right_hand\",\"pos\":[0,0.1,0]}"));
        var k = s.key("sword", 10).orElseThrow();
        assertEquals(10, k.t());
        near(new V3(1, 0, 0), k.pos());
        near(new V3(0, 20, 0), k.rot());
        near(new V3(1.5, 1.5, 1.5), k.scale());
        // on the way to a hand it is still what it left
        near(new V3(4, 0, 0), s.key("sword", 50).orElseThrow().pos());
    }

    @Test
    void pullingAThingInAHandMovesItWhereTheMouseGoes() {
        SceneProps s = scene(SWORD, track("sword", "{\"t\":0,\"on\":\"player\",\"at\":\"right_hand\"}"));
        Place hand = s.tie("sword", 10, TIES);
        V3 way = new V3(0.5, 0.2, -0.3), by = hand.back(way), was = hand.point(V3.ZERO), now = hand.point(by);
        near(way, new V3(now.x() - was.x(), now.y() - was.y(), now.z() - was.z()));
    }

    @org.junit.jupiter.api.Test
    void aTurnCanBeWrittenDownAgain() {
        double[][] all = {{0, 0, 0}, {-90, 130, 0}, {30, 200, -40}, {90, 45, 10}, {10, 725, 5}, {170, 20, 0}};
        for (double[] v : all) {
            var like = new dev.mce.data.model.V3(v[0], v[1], v[2]);
            var got = Place.angles(Place.turn(like), like);
            org.junit.jupiter.api.Assertions.assertEquals(like.x(), got.x(), 0.2, "pitch of " + like);
            org.junit.jupiter.api.Assertions.assertEquals(like.y(), got.y(), 0.2, "yaw of " + like);
            org.junit.jupiter.api.Assertions.assertEquals(like.z(), got.z(), 0.2, "roll of " + like);
        }
        Place hand = new Place(new dev.mce.data.model.V3(1, 2, 3), Place.turn(new dev.mce.data.model.V3(20, 70, -15)));
        Place thing = new Place(new dev.mce.data.model.V3(4, 1, 0), Place.turn(new dev.mce.data.model.V3(0, 33, 0)));
        Place again = hand.then(hand.inside(thing));
        org.junit.jupiter.api.Assertions.assertEquals(4, again.pos().x(), 1e-4);
        org.junit.jupiter.api.Assertions.assertEquals(33, again.yaw(), 1e-2);
    }
}
