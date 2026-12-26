package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.data.model.Enums.TalkView;
import dev.mce.data.model.V3;
import dev.mce.runtime.dialogue.TalkShots;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;

/** The cameras of a scene made of steps (D120): they stay on one side of those who talk, and out of the walls. */
final class StepShots {
    /** How much of the way from one place to another is free, 0..1. */
    interface Room {
        double free(V3 from, V3 to);
    }

    private static final double SAME = 0.6;

    private final JsonObject scene;
    private final Room room;
    private final StepBody bodies;
    /** Who stands around while a shot is chosen, but is not what it is about. */
    private List<V3> others = List.of();

    StepShots(JsonObject scene, Room room, StepBody bodies) {
        this.scene = scene;
        this.bodies = bodies;
        this.room = room;
    }

    /** The key of the camera that is on at a moment, or null. */
    private JsonObject last(int time) {
        int track = SceneKeys.find(scene, "camera");
        JsonObject out = null;
        if (track >= 0)
            for (var k : SceneKeys.keys(scene, track))
                if (SceneKeys.number(k.getAsJsonObject(), "t") <= time) out = k.getAsJsonObject();
        return out;
    }

    /** The author has given the picture to somebody's eyes: it is left alone. */
    private boolean eyes(int time) {
        JsonObject k = last(time);
        String how = k != null && k.has("perspective")
                ? k.get("perspective").getAsString()
                : scene.has("perspective") ? scene.get("perspective").getAsString() : "";
        return how.equals("first");
    }

    static V3 vec(JsonObject k, String field) {
        var a = k.getAsJsonArray(field);
        return new V3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    /** The side the camera was on, so left stays left; for the first one the side with more room. */
    private int side(TalkView view, V3 me, V3 them, int time) {
        JsonObject k = last(time);
        if (k != null && k.has("pos")) {
            V3 c = vec(k, "pos");
            double was = across(me, them, c);
            int same = across(me, them, TalkShots.of(view, me, them, 1, 0).from()) * was >= 0 ? 1 : -1;
            if (Math.abs(was) > 0.3 && clear(TalkShots.of(view, me, them, same, 0)) > 0.75) return same;
        }
        double right = clear(TalkShots.of(view, me, them, 1, 0)), left = clear(TalkShots.of(view, me, them, -1, 0));
        return right >= left ? 1 : -1;
    }

    /** On which side of the line between two a place is. */
    private static double across(V3 me, V3 them, V3 p) {
        return (them.x() - me.x()) * (p.z() - me.z()) - (them.z() - me.z()) * (p.x() - me.x());
    }

    private double free(TalkShots.Shot s) {
        return room.free(s.to(), s.from());
    }

    /** How good a shot is: no walls in it, and nobody else before the camera. */
    private double clear(TalkShots.Shot s) {
        V3 a = s.from(), b = s.to();
        double far = Math.max(0.1, StepBody.flat(a, b));
        for (V3 o : others) {
            double on = ((o.x() - a.x()) * (b.x() - a.x()) + (o.z() - a.z()) * (b.z() - a.z())) / far;
            double aside = Math.abs((o.x() - a.x()) * (b.z() - a.z()) - (o.z() - a.z()) * (b.x() - a.x())) / far;
            if (on > -0.6 && on < far - 0.7 && aside < 0.75 && a.y() < o.y() + 2.2) return free(s) * 0.5;
        }
        return free(s);
    }

    private void around(int time, V3... framed) {
        others = bodies.all(time).stream()
                .filter(o -> java.util.Arrays.stream(framed).allMatch(f -> StepBody.flat(o, f) > 0.4))
                .toList();
    }

    /** Both, the shoulder of one, the face of the other. {@code follow}: whom it looks after, or null. */
    void show(TalkView view, V3 me, V3 them, int time, String follow) {
        if (eyes(time)) return;
        around(time, me, them);
        put(TalkShots.of(view, me, them, side(view, me, them, time), 0), view.id, time, follow);
    }

    /** One body from its front, a little from the side, from head to knees. */
    void body(V3 eyes, double yaw, double far, int time) {
        if (eyes(time)) return;
        around(time, eyes);
        TalkShots.Shot best = null;
        for (int side : new int[] {1, -1}) {
            double a = Math.toRadians(yaw + side * 28);
            V3 from = new V3(eyes.x() + Math.cos(a) * far, eyes.y() - 0.05, eyes.z() + Math.sin(a) * far);
            var s = new TalkShots.Shot(from, new V3(eyes.x(), eyes.y() - 0.55, eyes.z()), 50);
            if (best == null || clear(s) > clear(best) + 0.05) best = s;
        }
        put(best, "body", time, null);
    }

    /** Somebody comes along a way: from beside it, near its end; the camera turns after them. */
    void way(V3 from, V3 to, int time, String who) {
        if (eyes(time)) return;
        double dx = to.x() - from.x(), dz = to.z() - from.z(), far = Math.max(0.1, Math.hypot(dx, dz));
        double off = Math.min(4, 2.4 + far * 0.15), on = far - Math.min(far / 2, 1.5);
        around(time, from);
        int first = side(TalkView.WIDE, from, to, time);
        TalkShots.Shot best = null;
        for (double up : new double[] {0.35, 1.5})
            for (int side : new int[] {first, -first}) {
                V3 at = new V3(
                        from.x() + dx / far * on - dz / far * off * side,
                        from.y() + up,
                        from.z() + dz / far * on + dx / far * off * side);
                var s = new TalkShots.Shot(at, new V3(from.x() + dx / 2, from.y() - 0.3, from.z() + dz / 2), 60);
                if (best == null || clear(best) < 0.75 && clear(s) > clear(best)) best = s;
            }
        put(best, "wide", time, who);
    }

    private void put(TalkShots.Shot s, String name, int time, String follow) {
        double part = free(s) >= 1 ? 1 : Math.max(0.25, free(s) - 0.12);
        V3 to = s.to(), f = s.from();
        V3 from = new V3(
                to.x() + (f.x() - to.x()) * part, to.y() + (f.y() - to.y()) * part, to.z() + (f.z() - to.z()) * part);
        JsonObject was = last(time);
        boolean same = was != null && was.has("pos") && was.has("rot") == (follow == null);
        if (same
                && near(vec(was, "pos"), from)
                && was.has("shot")
                && was.get("shot").getAsString().equals(name)) return;
        JsonObject k = new JsonObject();
        k.addProperty("t", time);
        k.addProperty("shot", name);
        if (time > 0) k.addProperty("cut", true);
        k.add("pos", SceneKeys.vec(from.x(), from.y(), from.z()));
        if (follow == null) {
            float[] r = SceneTimeline.lookAt(from, to);
            k.add("rot", SceneKeys.vec(r[0], r[1], 0));
        } else k.addProperty("target", follow);
        k.addProperty("fov", Math.round(s.fov()));
        SceneKeys.putCamera(scene, k);
    }

    private static boolean near(V3 a, V3 b) {
        return Math.hypot(Math.hypot(a.x() - b.x(), a.z() - b.z()), a.y() - b.y()) < SAME;
    }
}
