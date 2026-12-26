package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keys of single bones (D45). The file keeps one key for a moment with all bones in it; here each bone
 * has its own, so the head can be moved in time without the arms. Nothing is changed in place.
 */
final class BoneKeys {
    /** One bone at one time; without a bone it stands for a key that has none. */
    record Mark(String bone, int t) {}

    private BoneKeys() {}

    static int time(JsonElement key) {
        return SceneKeys.number(key.getAsJsonObject(), "t");
    }

    /** All marks at a moment. */
    static List<Mark> at(JsonArray keys, int t) {
        List<Mark> out = new ArrayList<>();
        for (JsonElement e : keys) {
            if (time(e) != t) continue;
            for (Part p : Part.ALL) if (PoseKeys.has(e.getAsJsonObject(), p.id())) out.add(new Mark(p.id(), t));
            if (out.isEmpty()) out.add(new Mark("", t));
        }
        return out;
    }

    private static boolean bare(JsonObject key) {
        for (String part : Part.FIELDS)
            if (key.has(part) && !key.getAsJsonObject(part).isEmpty()) return false;
        return true;
    }

    /** The keys with only the marked bones, or with all but them. */
    private static JsonArray some(JsonArray keys, Set<Mark> marks, boolean marked) {
        JsonArray out = new JsonArray();
        for (JsonElement e : keys) {
            JsonObject k = e.getAsJsonObject().deepCopy();
            int t = time(k);
            boolean bare = bare(k), touched = bare && marks.contains(new Mark("", t));
            for (String part : Part.FIELDS) {
                if (!k.has(part)) continue;
                JsonObject bones = k.getAsJsonObject(part);
                for (String id : List.copyOf(bones.keySet())) {
                    boolean mine = marks.contains(new Mark(id, t));
                    touched |= mine;
                    if (mine != marked) bones.remove(id);
                }
                if (bones.isEmpty()) k.remove(part);
            }
            boolean keep = marked ? touched : !touched || !bare && !bare(k);
            if (keep) out.add(k);
        }
        return out;
    }

    /** Without the marked ones; an animation needs a key, so the last one stays. */
    static JsonArray without(JsonArray keys, Set<Mark> marks) {
        JsonArray out = some(keys, marks, false);
        return out.isEmpty() ? keys.deepCopy() : out;
    }

    /** The marked ones moved in time; what stands at the new place gives way to them. */
    static JsonArray shift(JsonArray keys, Set<Mark> marks, int by) {
        return join(some(keys, marks, false), some(keys, marks, true), by);
    }

    /** The marked ones for later, with the time counted from the first of them. */
    static JsonArray copy(JsonArray keys, Set<Mark> marks) {
        JsonArray some = some(keys, marks, true);
        int first = some.isEmpty() ? 0 : time(some.get(0));
        return join(new JsonArray(), some, -first);
    }

    static JsonArray paste(JsonArray keys, JsonArray copied, int t) {
        return join(keys.deepCopy(), copied, t);
    }

    private static JsonArray join(JsonArray base, JsonArray more, int by) {
        List<JsonObject> all = new ArrayList<>();
        base.forEach(k -> all.add(k.getAsJsonObject()));
        for (JsonElement e : more) {
            JsonObject k = e.getAsJsonObject().deepCopy();
            int t = Math.max(0, time(k) + by);
            k.addProperty("t", t);
            JsonObject there =
                    all.stream().filter(o -> time(o) == t).findFirst().orElse(null);
            if (there == null) {
                all.add(k);
                continue;
            }
            if (bare(k)) continue;
            there.remove("free");
            for (String part : Part.FIELDS) {
                if (!k.has(part)) continue;
                if (!there.has(part)) there.add(part, new JsonObject());
                JsonObject to = there.getAsJsonObject(part);
                k.getAsJsonObject(part).entrySet().forEach(b -> to.add(b.getKey(), b.getValue()));
            }
        }
        all.sort(Comparator.comparingInt(BoneKeys::time));
        JsonArray out = new JsonArray();
        all.forEach(out::add);
        return out;
    }

    /** Where the marks are after {@link #shift}. */
    static Set<Mark> moved(Set<Mark> marks, int by) {
        Set<Mark> out = new HashSet<>();
        marks.forEach(m -> out.add(new Mark(m.bone, Math.max(0, m.t + by))));
        return out;
    }

    /** Sets how the marked keys go on to the next ones. */
    static JsonArray ease(JsonArray keys, Set<Mark> marks, String ease) {
        JsonArray out = keys.deepCopy();
        for (JsonElement e : out)
            if (marks.stream().anyMatch(m -> m.t == time(e)))
                e.getAsJsonObject().addProperty("ease", ease);
        return out;
    }
}
