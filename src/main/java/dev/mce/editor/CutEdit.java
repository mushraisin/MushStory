package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** What is done to many keys of a scene at once on its scale (D184). Undo is up to who calls. */
final class CutEdit {
    /** Copied keys, each with the kind of its track, counted from the first of them. */
    record Clip(List<SceneClip> keys) {}

    private CutEdit() {}

    /** Takes the picked keys away, and tracks that are left empty. */
    static void delete(JsonObject scene, Picks picks) {
        List<Shots.Shot> shots = Shots.of(scene);
        List<int[]> all = picks.places(scene);
        for (int i = all.size() - 1; i >= 0; i--) SceneKeys.remove(scene, all.get(i)[0], all.get(i)[1]);
        whole(scene, shots);
        picks.clear();
    }

    /** What is left of a shot whose beginning is gone still begins with a cut. */
    private static void whole(JsonObject scene, List<Shots.Shot> before) {
        java.util.Set<JsonObject> there = StepNotes.keys(scene);
        for (Shots.Shot s : before) {
            if (there.contains(s.first())) continue;
            for (JsonObject k : s.keys())
                if (there.contains(k)) {
                    if (s.number() > 1) k.addProperty("cut", true);
                    break;
                }
        }
    }

    static Clip copy(JsonObject scene, Picks picks) {
        List<SceneClip> out = new ArrayList<>();
        for (int[] at : picks.places(scene)) out.add(SceneClip.copy(scene, at[0], at[1]));
        out.sort(Comparator.comparingInt(c -> Shots.time(c.key())));
        return new Clip(out);
    }

    /**
     * Puts copied keys at a moment.
     *
     * @param onto a character to do what was copied from one other, or null
     * @return the new keys
     */
    static List<JsonObject> paste(JsonObject scene, Clip clip, int time, String onto) {
        List<JsonObject> out = new ArrayList<>();
        if (clip.keys.isEmpty()) return out;
        int from = Shots.time(clip.keys.getFirst().key());
        boolean one = clip.keys.stream()
                        .map(c -> SceneClip.target(c.track()))
                        .distinct()
                        .count()
                == 1;
        for (SceneClip c : clip.keys) {
            SceneClip to = one && onto != null && c.body() ? c.onto(onto) : c;
            int[] at = to.paste(scene, -1, time + Shots.time(c.key()) - from);
            out.add(SceneKeys.key(scene, at[0], at[1]));
        }
        return out;
    }

    /** How long what is copied is, to put a second one right after it. */
    static int length(JsonObject scene, Picks picks) {
        int from = Integer.MAX_VALUE, till = 0;
        for (int[] at : picks.places(scene)) {
            JsonObject k = SceneKeys.key(scene, at[0], at[1]);
            from = Math.min(from, Shots.time(k));
            till = Math.max(till, Shots.time(k) + SceneKeys.length(k));
        }
        return Math.max(10, till - from);
    }

    /** The times of the picked keys, to count a drag from. */
    static Map<JsonObject, Integer> times(JsonObject scene, Picks picks) {
        Map<JsonObject, Integer> out = new IdentityHashMap<>();
        for (int[] at : picks.places(scene)) {
            JsonObject k = SceneKeys.key(scene, at[0], at[1]);
            out.put(k, Shots.time(k));
        }
        return out;
    }

    /** Puts keys so many ticks from where they were at {@code from}; none goes before the beginning. */
    static void shift(JsonObject scene, Map<JsonObject, Integer> from, int by) {
        int least = from.values().stream().mapToInt(i -> i).min().orElse(0);
        int real = Math.max(by, -least);
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++) {
            boolean changed = false;
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                Integer was = from.get(k);
                if (was == null || Shots.time(k) == was + real) continue;
                StepNotes.moved(scene, t, k, was + real);
                k.addProperty("t", was + real);
                changed = true;
            }
            if (changed) order(scene, t);
        }
        SceneKeys.duration(scene, SceneKeys.duration(scene));
    }

    /** Keys stay in the order of time; those of one moment as they were. */
    private static void order(JsonObject scene, int track) {
        JsonArray keys = SceneKeys.keys(scene, track);
        List<JsonObject> all = new ArrayList<>();
        keys.forEach(k -> all.add(k.getAsJsonObject()));
        all.sort(Comparator.comparingInt(Shots::time));
        for (int i = 0; i < all.size(); i++) keys.set(i, all.get(i));
    }

    /** A body, a thing or the camera has one state at a moment: a key that came onto another one steps aside. */
    static void settle(JsonObject scene, Picks picks) {
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++) {
            String type = SceneKeys.track(scene, t).get("type").getAsString();
            if (!type.matches("camera|actor|prop|pose|anim|sky|planet")) continue;
            JsonArray keys = SceneKeys.keys(scene, t);
            for (int i = 1; i < keys.size(); i++) {
                JsonObject a = keys.get(i - 1).getAsJsonObject(), b = keys.get(i).getAsJsonObject();
                if (Shots.time(b) > Shots.time(a)) continue;
                int to = Shots.time(a) + 1;
                StepNotes.moved(scene, t, b, to);
                b.addProperty("t", to);
            }
        }
        SceneKeys.duration(scene, SceneKeys.duration(scene));
    }

    /** Whether the end of a key can be pulled: it says itself how long it goes on. */
    static boolean stretches(JsonObject key) {
        return key.has("ticks")
                || SoundWaves.sound(key)
                || key.has("hold") && key.get("hold").getAsJsonPrimitive().isNumber() && key.has("out");
    }

    static int end(JsonObject key) {
        return SoundWaves.sound(key) ? SoundWaves.till(key) : Shots.time(key) + SceneKeys.length(key);
    }

    /** The end of a key at a moment. */
    static void till(JsonObject key, int time) {
        if (SoundWaves.sound(key)) {
            SoundWaves.till(key, time);
            return;
        }
        String field = key.has("ticks") ? "ticks" : "hold";
        int other = SceneKeys.length(key) - SceneKeys.number(key, field);
        key.addProperty(field, Math.max(key.has("ticks") ? 2 : 0, time - Shots.time(key) - other));
    }

    /** The beginning of a key at a moment, its end stays. */
    static void from(JsonObject scene, int track, JsonObject key, int time) {
        int end = end(key);
        boolean sound = SoundWaves.sound(key);
        int t = sound ? SoundWaves.from(key, time) : Math.clamp(time, 0, Math.max(0, end - 2));
        StepNotes.moved(scene, track, key, t);
        key.addProperty("t", t);
        if (!sound) till(key, end);
        order(scene, track);
    }

    /** Everything from a moment on happens later, or earlier with less than 0; as much as there is room for. */
    static void room(JsonObject scene, int at, int by) {
        Map<JsonObject, Integer> later = new IdentityHashMap<>();
        int before = 0, first = Integer.MAX_VALUE;
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                if (Shots.time(k) >= at) {
                    later.put(k, Shots.time(k));
                    first = Math.min(first, Shots.time(k));
                } else before = Math.max(before, Shots.time(k) + 1);
            }
        int length = SceneKeys.duration(scene);
        int real = by >= 0 ? by : -Math.min(-by, Math.max(0, Math.min(first, length) - Math.max(at, before)));
        if (real == 0) return;
        shift(scene, later, real);
        SceneKeys.duration(scene, length + real);
    }
}
