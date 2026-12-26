package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Turns a recorded walk of the author into a few keys of an actor track (D28): only the moments
 * the movement changes stay, so the result can still be edited by hand.
 */
final class MotionTrack {
    /** One tick of the author, in the space of the scene. {@code swing}: a hand strike starts. */
    record Sample(V3 pos, float yaw, float pitch, boolean sneak, boolean swing, String item, String offItem) {}

    static final String EMPTY = "minecraft:air";
    private static final double PLACE = 0.07;
    private static final double TURN = 5;
    private static final double NOD = 8;

    /** A key and the track type it goes to. */
    record Made(String type, JsonObject key) {}

    private MotionTrack() {}

    /** {@code start}: the tick of the first sample. */
    static List<Made> keys(List<Sample> in, String who, int start) {
        List<Made> out = new ArrayList<>();
        if (in.isEmpty()) return out;
        float[] yaw = unwrap(in);
        TreeSet<Integer> keep = new TreeSet<>(List.of(0));
        keep.add(in.size() - 1);
        for (int i = 1; i < in.size(); i++)
            if (in.get(i).sneak() != in.get(i - 1).sneak()) keep.add(i);
        Integer[] fixed = keep.toArray(Integer[]::new);
        for (int i = 1; i < fixed.length; i++) split(in, yaw, fixed[i - 1], fixed[i], keep);

        List<Integer> at = List.copyOf(keep);
        for (int n = 0; n < at.size(); n++) {
            int i = at.get(n);
            Sample s = in.get(i);
            JsonObject k = key(start + i);
            k.add("pos", SceneKeys.vec(s.pos().x(), s.pos().y(), s.pos().z()));
            k.add("rot", SceneKeys.vec(Math.round(s.pitch()), Math.round(yaw[i]), 0));
            boolean walks =
                    n + 1 < at.size() && far(s.pos(), in.get(at.get(n + 1)).pos()) > 0.15;
            if (walks) k.addProperty("smooth", true);
            else k.addProperty("ease", "linear");
            if (s.sneak()) k.addProperty("gait", "mce:sneak");
            out.add(new Made("actor", k));
        }
        for (int i = 0; i < in.size(); i++) {
            Sample s = in.get(i);
            if (s.swing()) {
                JsonObject k = key(start + i);
                k.addProperty("anim", "mce:swing");
                k.addProperty("part", "upper");
                out.add(new Made("anim", k));
            }
            String item = i == 0 ? EMPTY : in.get(i - 1).item();
            String off = i == 0 ? EMPTY : in.get(i - 1).offItem();
            if (!item.equals(s.item())) out.add(new Made("event", hold(start + i, who, s.item(), false)));
            if (!off.equals(s.offItem())) out.add(new Made("event", hold(start + i, who, s.offItem(), true)));
        }
        return out;
    }

    private static JsonObject key(int t) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        return k;
    }

    private static JsonObject hold(int t, String who, String item, boolean off) {
        JsonObject k = key(t);
        k.addProperty("action", "hold");
        k.addProperty("actor", who);
        k.addProperty("item", item);
        if (off) k.addProperty("off", true);
        return k;
    }

    /** Yaw without the jump from 180 to -180, so a turn goes the way it went. */
    private static float[] unwrap(List<Sample> in) {
        float[] out = new float[in.size()];
        out[0] = in.get(0).yaw();
        for (int i = 1; i < out.length; i++) {
            float d = (in.get(i).yaw() - out[i - 1]) % 360;
            out[i] = out[i - 1] + (d > 180 ? d - 360 : d < -180 ? d + 360 : d);
        }
        return out;
    }

    /** Keeps the moment furthest from a straight way between two kept ones, as long as it matters. */
    private static void split(List<Sample> in, float[] yaw, int a, int b, TreeSet<Integer> keep) {
        if (b - a < 2) return;
        Sample p = in.get(a), q = in.get(b);
        int worst = -1;
        double most = 1;
        for (int i = a + 1; i < b; i++) {
            double u = (i - a) / (double) (b - a);
            Sample s = in.get(i);
            V3 line = new V3(
                    p.pos().x() + (q.pos().x() - p.pos().x()) * u,
                    p.pos().y() + (q.pos().y() - p.pos().y()) * u,
                    p.pos().z() + (q.pos().z() - p.pos().z()) * u);
            double off = Math.max(
                    far(s.pos(), line) / PLACE,
                    Math.max(
                            Math.abs(yaw[i] - (yaw[a] + (yaw[b] - yaw[a]) * u)) / TURN,
                            Math.abs(s.pitch() - (p.pitch() + (q.pitch() - p.pitch()) * u)) / NOD));
            if (off > most) {
                most = off;
                worst = i;
            }
        }
        if (worst < 0) return;
        keep.add(worst);
        split(in, yaw, a, worst, keep);
        split(in, yaw, worst, b, keep);
    }

    private static double far(V3 a, V3 b) {
        double x = a.x() - b.x(), y = a.y() - b.y(), z = a.z() - b.z();
        return Math.sqrt(x * x + y * y + z * z);
    }

    /** Puts a recording into a scene: what the same character did in that time before is replaced. */
    /** What was recorded from {@code start} on. */
    static void put(JsonObject scene, String who, int start, List<Sample> samples) {
        put(scene, who, start, start + samples.size(), keys(samples, who, start));
    }

    static void put(JsonObject scene, String who, int start, int end, List<Made> keys) {
        JsonArray tracks = SceneKeys.tracks(scene);
        for (int i = tracks.size() - 1; i >= 0; i--) {
            JsonObject t = tracks.get(i).getAsJsonObject();
            String type = t.get("type").getAsString();
            boolean theirs = t.has("target") && t.get("target").getAsString().equals(who);
            JsonArray all = SceneKeys.keys(scene, i);
            for (int n = all.size() - 1; n >= 0; n--) {
                JsonObject k = all.get(n).getAsJsonObject();
                int at = SceneKeys.number(k, "t");
                if (at < start || at > end) continue;
                boolean held = type.equals("event")
                        && k.has("action")
                        && k.get("action").getAsString().equals("hold")
                        && k.get("actor").getAsString().equals(who);
                if (held || theirs && (type.equals("actor") || type.equals("anim"))) all.remove(n);
            }
            if (all.isEmpty()) tracks.remove(i);
        }
        for (Made m : keys) SceneKeys.put(scene, track(scene, m.type(), who), m.key());
    }

    private static int track(JsonObject scene, String type, String who) {
        boolean own = !type.equals("event");
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            if (!t.get("type").getAsString().equals(type)) continue;
            if (!own || t.has("target") && t.get("target").getAsString().equals(who)) return i;
        }
        JsonObject t = new JsonObject();
        t.addProperty("type", type);
        if (own) t.addProperty("target", who);
        SceneKeys.tracks(scene).add(t);
        return SceneKeys.tracks(scene).size() - 1;
    }
}
