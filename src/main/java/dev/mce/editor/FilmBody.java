package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.data.model.V3;

/** One of a talk while it is made into something to look at (D185): where they are and what they do, key by key. */
final class FilmBody {
    /** Where somebody stands and how they are turned, in the space of the picture. */
    record At(V3 pos, double yaw) {}

    /** Blocks a tick at the usual speed of 0.8. */
    private static final double WALK = 0.13;

    private static final int TURN = 7;
    private static final double NECK = 50;
    /** Whoever is not there is far below everything. */
    private static final double GONE = -400;

    /** What they are called in the picture: "player", or a short name. */
    final String id;

    final JsonArray moves = new JsonArray(), anims = new JsonArray(), upper = new JsonArray(), faces = new JsonArray();
    /** What they do until something else is said; "" for nothing. */
    private String pose = "";
    /** Whom or what they look at because it was said so, else null: then at whoever speaks. */
    private JsonElement look;

    boolean gone;
    /** They have a seat or a place at a block and do not turn. */
    private boolean fixed;

    FilmBody(String id, At at, boolean here) {
        this.id = id;
        gone = !here;
        key(0, here ? at : far(at), null);
    }

    private static At far(At at) {
        return new At(new V3(at.pos().x(), GONE, at.pos().z()), at.yaw());
    }

    static double yaw(V3 from, V3 to) {
        return Math.toDegrees(Math.atan2(to.z() - from.z(), to.x() - from.x()));
    }

    static double flat(V3 a, V3 b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    // --- where they are ---

    private static int time(JsonElement k) {
        return k.getAsJsonObject().get("t").getAsInt();
    }

    private static At of(JsonObject k) {
        return new At(StepShots.vec(k, "pos"), StepShots.vec(k, "rot").y());
    }

    At at(int t) {
        JsonObject a = moves.get(0).getAsJsonObject(), b = null;
        for (JsonElement e : moves) {
            if (time(e) <= t) a = e.getAsJsonObject();
            else if (b == null) b = e.getAsJsonObject();
        }
        At from = of(a);
        if (b == null || a.has("ease") && a.get("ease").getAsString().equals("step")) return from;
        At to = of(b);
        double u = (t - time(a)) / (double) (time(b) - time(a));
        V3 p = from.pos(), q = to.pos();
        return new At(
                new V3(p.x() + (q.x() - p.x()) * u, p.y() + (q.y() - p.y()) * u, p.z() + (q.z() - p.z()) * u),
                from.yaw() + (to.yaw() - from.yaw()) * u);
    }

    /** When what they were sent for is done. */
    int done() {
        return time(moves.get(moves.size() - 1));
    }

    private JsonObject key(int t, At at, String ease) {
        for (int i = moves.size() - 1; i >= 0 && time(moves.get(i)) >= t; i--) moves.remove(i);
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.add("pos", SceneKeys.vec(at.pos().x(), at.pos().y(), at.pos().z()));
        k.add("rot", SceneKeys.vec(0, at.yaw(), 0));
        if (ease != null) k.addProperty("ease", ease);
        moves.add(k);
        return k;
    }

    /** Leaves off with where they were going, and is there from now on. */
    private JsonObject stop(int t, String ease) {
        JsonElement before = moves.get(moves.size() - 1).getAsJsonObject().get("lookAt");
        JsonObject k = key(t, at(t), ease);
        if (before != null) k.add("lookAt", before);
        return k;
    }

    /** Turns to a side of the world by the shorter way. */
    int turn(int t, double yaw) {
        At a = at(t);
        double by = Math.IEEEremainder(yaw - a.yaw(), 360);
        if (fixed || gone || Math.abs(by) < 4) return t;
        stop(t, null);
        next(t + TURN, new At(a.pos(), a.yaw() + by), null);
        return t + TURN;
    }

    private void next(int t, At at, String ease) {
        JsonElement look = moves.get(moves.size() - 1).getAsJsonObject().get("lookAt");
        JsonObject k = key(t, at, ease);
        if (look != null) k.add("lookAt", look);
    }

    /** Goes to a place in a line; when they are there. */
    int go(int t, V3 to, double speed, String gait) {
        up(t);
        At a = at(t);
        double far = flat(a.pos(), to);
        if (far < 0.12) return t;
        double way = a.yaw() + Math.IEEEremainder(yaw(a.pos(), to) - a.yaw(), 360);
        if (Math.abs(way - a.yaw()) > 20) {
            stop(t, null);
            next(t + 4, new At(a.pos(), way), "linear");
            t += 4;
        } else stop(t, "linear");
        if (gait != null) moves.get(moves.size() - 1).getAsJsonObject().addProperty("gait", gait);
        int there = t + Math.max(6, (int) Math.round(far / (WALK * speed / 0.8)));
        next(there, new At(to, way), null);
        return there;
    }

    /** Comes as near to somebody as {@code near} and turns to them. */
    int near(int t, V3 to, double near, double speed, String gait) {
        V3 from = at(t).pos();
        double far = flat(from, to);
        if (far > near + 0.1) {
            double u = near / far;
            t = go(t, new V3(to.x() + (from.x() - to.x()) * u, to.y(), to.z() + (from.z() - to.z()) * u), speed, gait);
        }
        return turn(t, yaw(at(t).pos(), to));
    }

    /** Sits down, lies down or works there. */
    int rest(int t, At there) {
        fixed = false;
        turn(t, there.yaw());
        int down = t + TURN + 14;
        At a = at(t + TURN);
        next(t + TURN, a, null);
        next(down, new At(there.pos(), a.yaw() + Math.IEEEremainder(there.yaw() - a.yaw(), 360)), null);
        fixed = true;
        return down;
    }

    void fix() {
        fixed = true;
    }

    /** Is at another place from this moment on. */
    void jump(int t, At at) {
        gone = false;
        fixed = false;
        if (t > 0) stop(t - 1, "step");
        key(t, at, null);
    }

    void vanish(int t) {
        if (gone) return;
        stop(Math.max(0, t - 1), "step");
        next(t, far(at(t)), null);
        gone = true;
    }

    // --- what they look at ---

    /** Looks at somebody because the author said so; null: again at whoever speaks. */
    void look(int t, JsonElement at) {
        look = at;
        glance(t, at);
    }

    /** Attends to whoever speaks, unless they were told to look elsewhere. */
    void heed(int t, FilmBody who) {
        if (look != null || gone || who == this || who.gone) return;
        glance(t, new JsonPrimitive(who.target()));
        double to = yaw(at(t).pos(), who.at(t).pos());
        if (done() <= t && Math.abs(Math.IEEEremainder(to - at(t).yaw(), 360)) > NECK) turn(t, to);
    }

    /** From now on the head is turned there, on the way as well. */
    private void glance(int t, JsonElement at) {
        if (gone) return;
        int i = moves.size();
        while (i > 0 && time(moves.get(i - 1)) > t) i--;
        if (i < moves.size()) { // on the way: one more key in the middle of it
            JsonObject before = moves.get(i - 1).getAsJsonObject(), k = before.deepCopy();
            if (time(before) < t) {
                At now = at(t);
                k.addProperty("t", t);
                k.add("pos", SceneKeys.vec(now.pos().x(), now.pos().y(), now.pos().z()));
                k.add("rot", SceneKeys.vec(0, now.yaw(), 0));
                moves.add(k);
                for (int n = moves.size() - 1; n > i; n--) moves.set(n, moves.get(n - 1));
                moves.set(i, k);
            } else i--;
        } else {
            stop(t, null);
            i = moves.size() - 1;
        }
        for (; i < moves.size(); i++) {
            JsonObject k = moves.get(i).getAsJsonObject();
            k.remove("lookAt");
            if (at != null) k.add("lookAt", at.deepCopy());
        }
    }

    /** How the picture names them as something to look at. */
    String target() {
        return id.equals("player") ? id : "actor:" + id;
    }

    // --- what they do ---

    private static JsonObject anim(int t, String anim, boolean loop, String part) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.addProperty("anim", anim);
        if (loop) k.addProperty("loop", true);
        if (part != null) k.addProperty("part", part);
        return k;
    }

    private static void put(JsonArray to, JsonObject k) {
        for (int i = to.size() - 1; i >= 0 && time(to.get(i)) >= time(k); i--) to.remove(i);
        to.add(k);
    }

    /** Stands, sits or works so until something else is said; "" for as usual. */
    void pose(int t, String anim, boolean loop) {
        if (anim.isEmpty() && pose.isEmpty()) return;
        pose = anim;
        put(anims, anim(t, anim.isEmpty() ? "mce:none" : anim, loop, null));
    }

    /** One movement over whatever they do. */
    void move(int t, String anim, int length) {
        boolean over = !pose.isEmpty() || done() > t;
        JsonArray to = over ? upper : anims;
        String part = over ? "upper" : null;
        put(to, anim(t, anim, false, part));
        put(to, anim(t + Math.max(1, length), "mce:none", false, part));
    }

    void face(int t, String anim) {
        put(faces, anim(t, anim, true, "face"));
    }

    /** Gets up or leaves off with it before they go somewhere. */
    private void up(int t) {
        fixed = false;
        pose(t, "", false);
    }

    /** The face that shows a mood while nothing is said. */
    static String face(String mood) {
        return "mce:face_" + switch (mood) {
            case "happy" -> "smile";
            case "surprised" -> "surprise";
            case "tired" -> "sleepy";
            case "asking" -> "doubt";
            case "lively" -> "grin";
            case "sad", "angry", "afraid", "sly", "nervous", "exhausted" -> mood;
            case "tearful" -> "almost_cry";
            case "crying" -> "cry";
            case "touched" -> "tears_of_joy";
            case "embarrassed" -> "blush";
            case "horrified" -> "horror";
            default -> "calm";
        };
    }
}
