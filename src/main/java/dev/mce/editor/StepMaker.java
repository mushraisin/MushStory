package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.data.model.Enums.TalkView;
import dev.mce.data.model.V3;
import dev.mce.editor.StepBody.At;
import dev.mce.runtime.anim.Speech;
import java.util.function.UnaryOperator;

/**
 * Makes tracks and keys of a step (D120): who goes where, when a hand is there, where the camera stands, how long it all
 * takes. What it makes are usual keys, to be changed by hand like all others.
 */
final class StepMaker {
    private static final int AFTER = 1_000_000, REST = 6;
    static final int TAIL = 20;

    /** What was made: the track and the key to go on with, and when the step begins and is over. */
    record Made(int[] at, int from, int till) {}

    private final StepBody b;
    private final StepShots shots;
    private final UnaryOperator<String> text;
    private int[] at = {-1, -1};
    private boolean together;
    /** Where the step goes in the list of steps, or -1: by its time. */
    private int place = -1;

    StepMaker(JsonObject scene, StepShots.Room room, UnaryOperator<String> text) {
        b = new StepBody(scene);
        shots = new StepShots(scene, room, b);
        this.text = text;
    }

    /**
     * Puts a step into a scene. What comes later in it waits until the step is over, unless they go on together.
     *
     * @param text makes a text of the story out of words and returns its key
     */
    static Made make(
            JsonObject scene,
            Step s,
            int time,
            boolean together,
            boolean camera,
            StepShots.Room room,
            UnaryOperator<String> text) {
        return new StepMaker(scene, room, text).put(s, time, Math.max(1, time), together, camera, -1);
    }

    /** {@code later}: when what waits for the end of the step begins. */
    Made put(Step s, int time, int later, boolean together, boolean camera, int place) {
        JsonObject scene = b.scene;
        this.together = together;
        this.place = place;
        int length = SceneKeys.duration(scene), end = lastKey(scene);
        boolean last = end <= Math.max(time, later == 1 ? 0 : later);
        if (!together) shift(scene, later, AFTER);
        int till = step(s, time, camera && !together);
        int by = till - (later == 1 && time == 0 ? 0 : later);
        if (!together) shift(scene, AFTER, by - AFTER);
        scene.addProperty("duration", 1);
        int least = camera || together ? 0 : length; // whoever films by hand has their own length
        SceneKeys.duration(scene, last ? Math.max(least, till + TAIL) : together ? length : length + by);
        return new Made(at, time, till);
    }

    /** When the last thing in the scene is over. */
    static int lastKey(JsonObject scene) {
        return SceneKeys.end(scene) <= 1 ? 0 : SceneKeys.end(scene);
    }

    static void shift(JsonObject scene, int from, int by) {
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                int at = SceneKeys.number(k, "t");
                if (at >= from) k.addProperty("t", at + by);
            }
        StepNotes.shift(scene, from, by);
    }

    /** Makes one step and writes it down; a ready one is written down as all it is made of. */
    private int step(Step s, int t, boolean camera) {
        if (!s.parts().isEmpty()) return does(s, t, camera);
        var before = StepNotes.keys(b.scene);
        int till = does(s, t, camera);
        b.hold(before, till - 1);
        int put = StepNotes.add(b.scene, s, t, till, together, camera || together, before, place);
        if (place >= 0) place = put + 1;
        return till;
    }

    private int does(Step s, int t, boolean camera) {
        return switch (s.does()) {
            case SAY -> say(s, t, camera);
            case GO, RUN, LOOK -> go(s, t, camera);
            case SHOW -> show(s, t, camera);
            case TAKE -> take(s, t, camera);
            case PUT -> put(s, t, camera);
            case GIVE, SHAKE, HUG, PAT, PUSH -> meet(s, t, camera);
            case SIT -> sit(s, t, camera);
            case STAND -> {
                int up = b.up(s.who(), t);
                yield Math.max(up, t + 12) + REST;
            }
            case LEAVE -> leave(s, t, camera);
            case PAUSE -> t + 20;
            case FADE -> {
                b.event(t, "fade", "in", 20, "hold", 15, "out", 20);
                yield t + 55;
            }
            case MEETING, TALK, GIFT, QUARREL, PARTING -> {
                int[] first = null;
                for (Step part : s.parts()) {
                    t = step(part, t, camera);
                    if (first == null && part.does() == Step.Does.SAY) first = at;
                }
                at = first;
                yield t;
            }
        };
    }

    private int say(Step s, int t, boolean camera) {
        String who = s.who(), to = s.to();
        if (to.isEmpty()) to = listener(who, t);
        int ticks = Speech.reads(s.words());
        if (!to.isEmpty()) {
            b.face(who, b.place(to, t), StepBody.target(to), t);
            if (!b.thing(to)) b.face(to, b.at(who, t).pos(), StepBody.target(who), t);
        }
        JsonObject k = new JsonObject();
        k.addProperty("text", text.apply(s.words().isBlank() ? "..." : s.words()));
        if (b.npc(who) != null) k.addProperty("speaker", b.npc(who));
        k.addProperty("ticks", ticks);
        if (camera) line(who, to, t);
        for (int a = t; a == t || a + 40 < t + ticks; a += 46) b.anim(who, "talk", "upper", false, a);
        JsonObject track = new JsonObject();
        track.addProperty("type", "subtitle");
        com.google.gson.JsonArray keys = new com.google.gson.JsonArray();
        keys.add(k);
        track.add("keys", keys);
        at = SceneOffers.whole(b.scene, track, t);
        return t + ticks + REST;
    }

    /** Whom somebody talks to when nobody says it: the one who is nearest. */
    private String listener(String who, int t) {
        String out = "";
        double best = 12;
        for (String o : b.others(who)) {
            double far = StepBody.flat(b.at(who, t).pos(), b.at(o, t).pos());
            if (far >= best) continue;
            best = far;
            out = o;
        }
        return out;
    }

    /** The picture of a line, as in a talk: both, then over the shoulder, then the face. */
    private void line(String who, String to, int t) {
        At me = b.at(who, t);
        if (to.isEmpty()) {
            shots.body(me.eyes(), me.yaw(), 2.6, t);
            return;
        }
        int lines = 0;
        String before = null;
        int words = SceneKeys.find(b.scene, "subtitle");
        if (words >= 0)
            for (var e : SceneKeys.keys(b.scene, words)) {
                JsonObject k = e.getAsJsonObject();
                if (SceneKeys.number(k, "t") >= AFTER) break;
                lines++;
                before = k.has("speaker") ? k.get("speaker").getAsString() : "player";
            }
        String is = b.npc(who) == null ? "player" : b.npc(who);
        TalkView view = lines % 6 == 0 ? TalkView.BOTH : is.equals(before) ? TalkView.FACE : TalkView.SHOULDER;
        V3 other = b.thing(to) ? b.place(to, t) : b.at(to, t).eyes();
        shots.show(view, other, me.eyes(), t, null);
    }

    private int go(Step s, int t, boolean camera) {
        String who = s.who();
        boolean body = !s.to().isEmpty();
        V3 to = body ? b.place(s.to(), t) : s.at().pos();
        String look = body ? StepBody.target(s.to()) : null;
        At me = b.at(who, t);
        if (s.does() == Step.Does.LOOK) {
            int done = b.face(who, to, look, t);
            At now = b.at(who, done);
            if (camera) shots.body(now.eyes(), now.yaw(), 2.4, t);
            return Math.max(done, t + 14) + REST;
        }
        boolean run = s.does() == Step.Does.RUN;
        if (camera) way(who, me, to, t);
        int done =
                body ? b.near(who, to, b.thing(s.to()) ? 0.8 : 1.4, look, run, t) : b.go(who, to, null, null, run, t);
        return done + REST;
    }

    /** From aside, over all of the way; the camera turns after the one who goes. */
    private void way(String who, At me, V3 to, int t) {
        shots.way(me.eyes(), new V3(to.x(), me.eyes().y(), to.z()), t, StepBody.target(who));
    }

    private int show(Step s, int t, boolean camera) {
        String who = s.who();
        if (!s.to().isEmpty()) b.face(who, b.place(s.to(), t), StepBody.target(s.to()), t);
        Step.Gesture g = Step.Gesture.of(s.with());
        At me = b.at(who, t + 8);
        if (camera) shots.body(me.eyes(), me.yaw(), 3, t);
        b.anim(who, g.id(), null, g.stays(), t);
        if (!g.stays()) b.anim(who, "none", null, false, t + g.ticks());
        return t + g.ticks() + REST;
    }

    /** The picture of somebody and of a place before them. */
    private void before(String who, V3 what, int t) {
        V3 eyes = b.at(who, t).eyes();
        V3 low = new V3(what.x(), Math.max(what.y(), eyes.y() - 0.7), what.z());
        shots.show(TalkView.BOTH, eyes, low, t, null);
    }

    /** Goes there if it is far; the picture of the way, then of what is done. Returns when they are there. */
    private int come(String who, V3 to, double near, String look, int t, boolean camera) {
        At me = b.at(who, t);
        boolean far = StepBody.flat(me.pos(), to) > near + 2;
        if (camera && far) way(who, me, to, t);
        return b.near(who, to, near, look, false, t);
    }

    private int take(Step s, int t, boolean camera) {
        V3 thing = b.place(s.to(), t);
        int there = come(s.who(), thing, 0.6, StepBody.target(s.to()), t, camera);
        if (camera) before(s.who(), thing, there);
        boolean low = thing.y() - b.at(s.who(), there).pos().y() < 0.7;
        if (low) b.anim(s.who(), "pick_up", null, false, there);
        else b.event(there, "touch", "actor", s.who(), "to", s.to(), "ticks", 22, "blend", 9);
        b.hand(s.to(), s.who(), there + (low ? 18 : 10));
        return there + (low ? 40 : 24) + REST;
    }

    private int put(Step s, int t, boolean camera) {
        V3 to = s.at().pos();
        String thing = b.carried(s.who(), t);
        int there = come(s.who(), to, 0.6, null, t, camera);
        if (camera) before(s.who(), to, there);
        boolean low = to.y() - b.at(s.who(), there).pos().y() < 0.7;
        if (low) b.anim(s.who(), "pick_up", null, false, there);
        else {
            b.event(there, "touch", "actor", s.who(), "ticks", 22, "blend", 9);
            JsonObject k = null;
            int track = SceneKeys.find(b.scene, "event");
            for (var e : SceneKeys.keys(b.scene, track))
                if (e.getAsJsonObject().get("action").getAsString().equals("touch")
                        && SceneKeys.number(e.getAsJsonObject(), "t") == there) k = e.getAsJsonObject();
            k.add("pos", SceneKeys.vec(to.x(), to.y() + 0.1, to.z()));
        }
        int down = there + (low ? 18 : 10);
        if (thing != null) b.lay(thing, to, down);
        else b.event(down, "hold", "actor", s.who(), "item", "minecraft:air");
        return there + (low ? 40 : 24) + REST;
    }

    /** What two do together: one comes, the other turns to them. */
    private int meet(Step s, int t, boolean camera) {
        String who = s.who(), to = s.to();
        double near = switch (s.does()) {
            case HUG -> 0.5;
            case PAT -> 0.75;
            default -> 0.85;
        };
        b.up(to, t);
        int there = come(who, b.at(to, t).pos(), near, StepBody.target(to), t, camera);
        int met = b.face(to, b.at(who, there).pos(), StepBody.target(who), Math.max(t, there - 8));
        there = Math.max(there, met);
        if (camera)
            shots.show(TalkView.BOTH, b.at(who, there).eyes(), b.at(to, there).eyes(), there, null);
        return switch (s.does()) {
            case HUG -> touch(there, 60, "actor", who, "hand", "both", "to", to, "at", "back", "mutual", true);
            case SHAKE -> touch(there, 40, "actor", who, "to", to, "at", "right_hand", "mutual", true);
            case PAT -> touch(there, 40, "actor", who, "to", to, "at", "right_shoulder");
            case PUSH -> push(who, to, there);
            default -> give(s, there);
        };
    }

    private int touch(int t, int ticks, Object... fields) {
        Object[] all = java.util.Arrays.copyOf(fields, fields.length + 2);
        all[fields.length] = "ticks";
        all[fields.length + 1] = ticks;
        b.event(t, "touch", all);
        return t + ticks + REST;
    }

    private int push(String who, String to, int t) {
        b.event(t, "touch", "actor", who, "hand", "both", "to", to, "at", "chest", "ticks", 16, "blend", 5);
        b.event(t + 6, "shake", "power", 0.12, "ticks", 8);
        b.anim(to, "stagger", null, false, t + 6);
        At at = b.at(to, t + 6);
        V3 from = b.at(who, t).pos();
        double far = Math.max(0.1, StepBody.flat(from, at.pos()));
        V3 back = new V3(
                at.pos().x() + (at.pos().x() - from.x()) / far * 0.9,
                at.pos().y(),
                at.pos().z() + (at.pos().z() - from.z()) / far * 0.9);
        b.stand(to, t + 6, at.pos(), at.yaw(), null);
        b.stand(to, t + 16, back, at.yaw(), null);
        return t + 30 + REST;
    }

    /** The thing goes from hand to hand while the hands meet. */
    private int give(Step s, int t) {
        String who = s.who(), to = s.to(), thing = b.carried(who, t);
        touch(t, 34, "actor", who, "to", to, "at", "right_hand", "mutual", true, "blend", 12);
        if (thing != null && s.with().isEmpty()) b.hand(thing, to, t + 17);
        else {
            String item = s.with().isEmpty() ? "minecraft:paper" : s.with();
            b.event(t, "hold", "actor", who, "item", item);
            b.event(t + 17, "hold", "actor", who, "item", "minecraft:air");
            b.event(t + 17, "hold", "actor", to, "item", item);
        }
        return t + 34 + REST;
    }

    private int sit(Step s, int t, boolean camera) {
        String who = s.who();
        if (s.at() == null) {
            b.anim(who, "sit", null, true, b.up(who, t));
            At me = b.at(who, t);
            if (camera) shots.body(StepBody.up(me.eyes(), -0.6), me.yaw(), 3.2, t);
            return t + 24 + REST;
        }
        V3 seat = s.at().pos(), front = s.at().front() == null ? seat : s.at().front();
        At me = b.at(who, t);
        boolean far = StepBody.flat(me.pos(), front) > 2;
        if (camera && far) way(who, me, front, t);
        double a = Math.toRadians(s.at().yaw());
        V3 ahead = new V3(front.x() + Math.cos(a) * 3, front.y(), front.z() + Math.sin(a) * 3);
        int there = b.go(who, front, ahead, null, false, t);
        double yaw = b.at(who, there).yaw();
        b.stand(who, there, front, yaw, null);
        b.stand(who, there + 14, seat, yaw, null);
        b.anim(who, "sit_chair", null, true, there + 2);
        if (camera) shots.body(StepBody.up(seat, 1.3), yaw, 3.2, there);
        return there + 26 + REST;
    }

    /** Away from the others, or from the camera. */
    private int leave(Step s, int t, boolean camera) {
        At me = b.at(s.who(), t);
        double x = 0, z = 0;
        for (String o : b.others(s.who())) {
            V3 p = b.at(o, t).pos();
            double far = Math.max(0.3, StepBody.flat(p, me.pos()));
            x += (me.pos().x() - p.x()) / far / far / far; // the nearest counts most
            z += (me.pos().z() - p.z()) / far / far / far;
        }
        double all = Math.hypot(x, z);
        if (all < 0.0001) {
            x = Math.cos(Math.toRadians(me.yaw()));
            z = Math.sin(Math.toRadians(me.yaw()));
            all = 1;
        }
        V3 to = new V3(me.pos().x() + x / all * 7, me.pos().y(), me.pos().z() + z / all * 7);
        String other = listener(s.who(), t);
        // over the shoulder of the one who stays
        if (camera && !other.isEmpty())
            shots.show(TalkView.SHOULDER, b.at(other, t).eyes(), me.eyes(), t, StepBody.target(s.who()));
        else if (camera) way(s.who(), me, to, t);
        return b.go(s.who(), to, null, "", false, t) + REST;
    }
}
