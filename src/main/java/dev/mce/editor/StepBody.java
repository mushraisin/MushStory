package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The bodies and things of a scene while a step is put into it (D120): where they are, how they get somewhere. */
final class StepBody {
    /** Blocks a tick: a walk, and what is a run already. */
    private static final double WALK = 0.12, RUN = 0.24;

    private static final int TURN = 8;
    /** Movements of a body that go on until another one. */
    private static final Set<String> STAYS =
            Set.of("sit", "sit_chair", "kneel", "lie", "cross_arms", "hands_up", "cower", "think", "cry");

    /** Where somebody stands, and how they are turned. */
    record At(V3 pos, double yaw) {
        V3 eyes() {
            return up(pos, SceneTimeline.EYE);
        }
    }

    final JsonObject scene;

    StepBody(JsonObject scene) {
        this.scene = scene;
    }

    static V3 up(V3 p, double by) {
        return new V3(p.x(), p.y() + by, p.z());
    }

    static double flat(V3 a, V3 b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    static double yaw(V3 from, V3 to) {
        return Math.toDegrees(Math.atan2(to.z() - from.z(), to.x() - from.x()));
    }

    private SceneTimeline line() {
        JsonObject all = new JsonObject();
        scene.entrySet().forEach(e -> all.add(e.getKey(), e.getValue()));
        all.addProperty("duration", 1); // what waits for the step is far away, a scene is never so long
        all.remove("editor");
        return SceneDef.CODEC
                .parse(JsonOps.INSTANCE, all)
                .result()
                .map(s -> new SceneTimeline(s, Map.of()))
                .orElse(null);
    }

    private static JsonObject named(JsonObject scene, String list, String id) {
        if (scene.has(list))
            for (var e : scene.getAsJsonArray(list))
                if (e.getAsJsonObject().get("id").getAsString().equals(id)) return e.getAsJsonObject();
        return null;
    }

    boolean thing(String id) {
        return named(scene, "props", id) != null;
    }

    /** The character of the story behind a body, or null for the player. */
    String npc(String id) {
        JsonObject a = named(scene, "actors", id);
        return a == null ? null : a.get("npc").getAsString();
    }

    /** Whether all whom a step is about are still in the scene. */
    boolean knows(Step s) {
        for (String id : new String[] {s.who(), s.to()})
            if (!id.isEmpty() && !id.equals("player") && npc(id) == null && !thing(id)) return false;
        return true;
    }

    At at(String who, int time) {
        var line = line();
        var pose = line == null ? java.util.Optional.<dev.mce.runtime.timeline.Pose>empty() : line.actor(who, time);
        if (pose.isPresent()) return new At(pose.get().pos(), pose.get().yaw());
        JsonObject a = named(scene, "actors", who);
        V3 pos = a != null && a.has("spawn") ? StepShots.vec(a, "spawn") : new V3(0, 0, 0);
        return new At(pos, a == null ? 0 : yaw(pos, new V3(0, 0, 0)));
    }

    /** The place of a body or of a thing. */
    V3 place(String id, int time) {
        if (!thing(id)) return at(id, time).pos();
        var line = line();
        if (line == null) return new V3(0, 0, 0);
        return line.props().middle(id, time, line.props().rough()).orElse(new V3(0, 0, 0));
    }

    private int track(String type, String who, boolean upper) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            if (!type.equals(t.get("type").getAsString()) || !t.has("target")) continue;
            if (!who.equals(t.get("target").getAsString())) continue;
            if (type.equals("anim") && upper != upper(i)) continue;
            return i;
        }
        JsonObject t = new JsonObject();
        t.addProperty("type", type);
        t.addProperty("target", who);
        t.add("keys", new JsonArray());
        SceneKeys.tracks(scene).add(t);
        return SceneKeys.tracks(scene).size() - 1;
    }

    /** What the arms do lies over what the body does, so it has a track of its own. */
    private boolean upper(int track) {
        for (var k : SceneKeys.keys(scene, track)) if (k.getAsJsonObject().has("part")) return true;
        return false;
    }

    /** Whether nobody has said yet where somebody stands. */
    private boolean unplaced(String who) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            boolean mine = t.get("type").getAsString().equals("actor") && t.has("target");
            if (mine && t.get("target").getAsString().equals(who))
                return SceneKeys.keys(scene, i).isEmpty();
        }
        return true;
    }

    /** Somebody is at a place at a moment. What was said about that moment before is said better now. */
    void stand(String who, int time, V3 pos, Double yaw, String look) {
        At before = at(who, time);
        if (time > 0 && unplaced(who)) stand(who, 0, before.pos(), before.yaw(), null);
        int track = track("actor", who, false);
        JsonObject key = new JsonObject();
        JsonArray keys = SceneKeys.keys(scene, track);
        for (int i = keys.size() - 1; i >= 0; i--) {
            JsonObject k = keys.get(i).getAsJsonObject();
            if (SceneKeys.number(k, "t") > time) continue;
            if (look == null && k.has("lookAt"))
                look = k.get("lookAt").isJsonPrimitive() ? k.get("lookAt").getAsString() : null;
            if (SceneKeys.number(k, "t") == time) keys.remove(i);
            break;
        }
        key.addProperty("t", time);
        key.add("pos", SceneKeys.vec(pos.x(), pos.y(), pos.z()));
        if (yaw != null) key.add("rot", SceneKeys.vec(0, yaw, 0));
        if (look != null && !look.isEmpty() && !look.equals(target(who))) key.addProperty("lookAt", look);
        SceneKeys.put(scene, track, key);
    }

    /** Whoever has just come somewhere stays there until {@code time}, and does not slide on to what is later. */
    void hold(java.util.Set<JsonObject> before, int time) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            if (!SceneKeys.track(scene, i).get("type").getAsString().equals("actor")) continue;
            JsonArray keys = SceneKeys.keys(scene, i);
            int k = keys.size() - 1;
            while (k >= 0 && SceneKeys.number(keys.get(k).getAsJsonObject(), "t") > time) k--;
            if (k < 0 || k == keys.size() - 1 || before.contains(keys.get(k).getAsJsonObject())) continue;
            if (SceneKeys.number(keys.get(k).getAsJsonObject(), "t") == time) continue;
            JsonObject stays = keys.get(k).getAsJsonObject().deepCopy();
            stays.addProperty("t", time);
            SceneKeys.put(scene, i, stays);
        }
    }

    static String target(String id) {
        return id.equals("player") ? id : "actor:" + id;
    }

    /** Turns to something; returns when it is done. */
    int face(String who, V3 to, String look, int time) {
        At a = at(who, time);
        if (flat(a.pos(), to) < 0.05) return time;
        double yaw = yaw(a.pos(), to), by = Math.IEEEremainder(yaw - a.yaw(), 360);
        if (Math.abs(by) < 20) {
            stand(who, time, a.pos(), a.yaw(), look);
            return time;
        }
        stand(who, time, a.pos(), a.yaw(), look);
        stand(who, time + TURN, a.pos(), a.yaw() + by, look);
        return time + TURN;
    }

    /** Goes to a place and turns to what is there; returns when it is done. */
    int go(String who, V3 to, V3 turned, String look, boolean run, int time) {
        time = up(who, time);
        At a = at(who, time);
        double far = flat(a.pos(), to);
        if (far < 0.15) return turned == null ? time : face(who, turned, look, time);
        int there = time + Math.max(8, (int) Math.round(far / (run ? RUN : WALK)));
        stand(who, time, a.pos(), null, look);
        if (turned == null || flat(to, turned) < 0.05) {
            stand(who, there, to, yaw(a.pos(), to), look);
            return there;
        }
        double way = yaw(a.pos(), to), by = Math.IEEEremainder(yaw(to, turned) - way, 360);
        stand(who, there, to, way, look);
        if (Math.abs(by) < 10) return there;
        stand(who, there + TURN, to, way + by, look);
        return there + TURN;
    }

    /** Comes as near to something as {@code near}, from where somebody is. */
    int near(String who, V3 to, double near, String look, boolean run, int time) {
        time = up(who, time);
        V3 from = at(who, time).pos();
        double far = flat(from, to);
        if (far <= near + 0.12 && far >= near - 0.3) return face(who, to, look, time);
        double u = far < 0.05 ? 0 : near / far, dx = far < 0.05 ? -near : (from.x() - to.x()) * u;
        V3 at = new V3(to.x() + dx, from.y(), to.z() + (from.z() - to.z()) * u);
        return go(who, at, to, look, run, time);
    }

    /** Ends what somebody was doing: gets up from a chair, takes the arms down. Returns when it is done. */
    int up(String who, int time) {
        boolean sat = false;
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i), last = null;
            if (!t.get("type").getAsString().equals("anim") || !t.has("target")) continue;
            if (!t.get("target").getAsString().equals(who)) continue;
            for (var k : SceneKeys.keys(scene, i))
                if (SceneKeys.number(k.getAsJsonObject(), "t") <= time) last = k.getAsJsonObject();
            if (last == null || !STAYS.contains(last.get("anim").getAsString().replace("mce:", ""))) continue;
            sat |= last.get("anim").getAsString().equals("mce:sit_chair");
            JsonObject none = new JsonObject();
            none.addProperty("t", time);
            none.addProperty("anim", "mce:none");
            if (last.has("part")) none.add("part", last.get("part").deepCopy());
            SceneKeys.put(scene, i, none);
        }
        if (!sat) return time;
        At a = at(who, time);
        V3 before = null; // where they stood before they sat down
        for (var k : SceneKeys.keys(scene, track("actor", who, false))) {
            JsonObject key = k.getAsJsonObject();
            if (SceneKeys.number(key, "t") > time) break;
            V3 p = StepShots.vec(key, "pos");
            if (flat(p, a.pos()) > 0.2) before = p;
        }
        if (before == null) return time;
        stand(who, time, a.pos(), a.yaw(), null);
        stand(who, time + 12, before, a.yaw(), null);
        return time + 12;
    }

    void anim(String who, String anim, String part, boolean loop, int time) {
        JsonObject k = new JsonObject();
        k.addProperty("t", time);
        k.addProperty("anim", anim.contains(":") ? anim : "mce:" + anim);
        if (part != null) k.addProperty("part", part);
        if (loop) k.addProperty("loop", true);
        SceneKeys.put(scene, track("anim", who, part != null), k);
    }

    void event(int time, String action, Object... fields) {
        JsonObject k = new JsonObject();
        k.addProperty("action", action);
        for (int i = 0; i < fields.length; i += 2) {
            if (fields[i + 1] instanceof Number n) k.addProperty((String) fields[i], n);
            else if (fields[i + 1] instanceof Boolean b) k.addProperty((String) fields[i], b);
            else k.addProperty((String) fields[i], (String) fields[i + 1]);
        }
        SceneOffers.whole(scene, k, time);
    }

    /** The thing somebody has in the hand, or null. */
    String carried(String who, int time) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            if (!HereKeys.thing(scene, i)) continue;
            JsonObject last = null;
            for (var k : SceneKeys.keys(scene, i))
                if (SceneKeys.number(k.getAsJsonObject(), "t") <= time) last = k.getAsJsonObject();
            if (last != null && last.has("on") && last.get("on").getAsString().equals(who))
                return SceneKeys.track(scene, i).get("target").getAsString();
        }
        return null;
    }

    /** The thing is in a hand from now on. */
    void hand(String thing, String who, int time) {
        JsonObject k = new JsonObject();
        k.addProperty("t", time);
        k.addProperty("on", who);
        k.addProperty("at", "right_hand");
        k.addProperty("ease", "step");
        thing(thing, k);
    }

    /** The thing lies at a place from now on. */
    void lay(String thing, V3 at, int time) {
        JsonObject k = new JsonObject(), prop = named(scene, "props", thing);
        boolean item = prop != null && prop.has("item");
        k.addProperty("t", time);
        k.add("pos", SceneKeys.vec(at.x(), at.y() + (item ? 0.03 : 0), at.z()));
        if (item) k.add("rot", SceneKeys.vec(-90, 0, 0));
        thing(thing, k);
    }

    private void thing(String id, JsonObject key) {
        SceneKeys.put(scene, track("prop", id, false), key);
    }

    /** Where all bodies of the scene are; the player only if the scene has said it. */
    List<V3> all(int time) {
        List<V3> out = new java.util.ArrayList<>();
        if (!unplaced("player")) out.add(at("player", time).pos());
        for (String id : others("player")) out.add(at(id, time).pos());
        return out;
    }

    List<String> others(String who) {
        List<String> out = new java.util.ArrayList<>();
        if (!who.equals("player") && (named(scene, "actors", who) != null)) out.add("player");
        if (scene.has("actors"))
            for (var e : scene.getAsJsonArray("actors")) {
                String id = e.getAsJsonObject().get("id").getAsString();
                if (!id.equals(who)) out.add(id);
            }
        return out;
    }
}
