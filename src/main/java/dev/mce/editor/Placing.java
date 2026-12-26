package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Supplier;

/**
 * Where somebody, a thing or the camera is put with the mouse (D184). One rule for all: with one key it just stands
 * somewhere else; with two and more the key at the time mark is changed, or a new one is made there. What was done can
 * be turned into the other way afterwards.
 */
final class Placing {
    enum Did {
        /** The key at the time mark. */
        CHANGED,
        /** The only key, which is not at the time mark. */
        MOVED,
        /** A new key at the time mark. */
        NEW
    }

    /** What belongs to one moment and not to the next key too. */
    private static final String[] ONCE = {"cut", "hold", "shot"};

    final int track, time;
    final Did did;
    /** The key to change. */
    final JsonObject key;

    private final List<JsonObject> group;
    private final JsonObject before;

    /**
     * @param group the keys that go together: all of a body or of a thing, or those of one shot
     * @param made puts a new key at the time mark and gives it
     */
    Placing(int track, List<JsonObject> group, int time, Supplier<JsonObject> made) {
        this.track = track;
        this.group = List.copyOf(group);
        this.time = time;
        JsonObject now = null;
        for (JsonObject k : group) if (Shots.time(k) == time) now = k;
        did = now != null ? Did.CHANGED : group.size() == 1 ? Did.MOVED : Did.NEW;
        key = now != null ? now : did == Did.MOVED ? group.getFirst() : made.get();
        before = key.deepCopy();
    }

    /** There is another way that makes sense. */
    boolean other() {
        return did == Did.NEW || did == Did.MOVED && time > Shots.time(key);
    }

    /** The other way; the key that is left to go on with. */
    JsonObject turn(JsonObject scene) {
        return did == Did.NEW ? everywhere(scene) : here(scene);
    }

    /** The only key is as it was, and what was done comes at the time mark. */
    private JsonObject here(JsonObject scene) {
        JsonObject made = key.deepCopy();
        for (String f : ONCE) made.remove(f);
        made.addProperty("t", time);
        List.copyOf(key.keySet()).forEach(key::remove);
        before.entrySet().forEach(e -> key.add(e.getKey(), e.getValue()));
        SceneKeys.put(scene, track, made);
        return made;
    }

    /** All keys go as far as the new one went, and the new one is not needed. */
    private JsonObject everywhere(JsonObject scene) {
        for (String f : new String[] {"pos", "rot", "offset"}) {
            JsonArray a = before.getAsJsonArray(f), b = key.getAsJsonArray(f);
            if (a == null || b == null) continue;
            for (JsonObject k : group) {
                if (k == key || !k.has(f)) continue;
                JsonArray c = k.getAsJsonArray(f);
                double[] to = new double[3];
                for (int i = 0; i < 3; i++)
                    to[i] = c.get(i).getAsDouble() + b.get(i).getAsDouble() - a.get(i).getAsDouble();
                k.add(f, SceneKeys.vec(to));
            }
        }
        JsonArray keys = SceneKeys.keys(scene, track);
        for (int i = keys.size() - 1; i >= 0; i--) if (keys.get(i) == key) keys.remove(i);
        return group.getFirst();
    }
}
