package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** The keys of a scene that are picked, by themselves and not by their numbers, so they stay picked when moved (D184). */
final class Picks {
    private final Set<JsonObject> all = Collections.newSetFromMap(new IdentityHashMap<>());
    private JsonObject last;

    boolean has(JsonObject key) {
        return all.contains(key);
    }

    java.util.Collection<JsonObject> all() {
        return all;
    }

    int size() {
        return all.size();
    }

    boolean empty() {
        return all.isEmpty();
    }

    /** The one picked last, whose settings are shown; or null. */
    JsonObject last() {
        return last;
    }

    void clear() {
        all.clear();
        last = null;
    }

    void only(JsonObject key) {
        clear();
        add(key);
    }

    void add(JsonObject key) {
        if (key == null) return;
        all.add(key);
        last = key;
    }

    void only(Collection<JsonObject> keys) {
        clear();
        keys.forEach(this::add);
        if (!keys.isEmpty()) last = keys.iterator().next();
    }

    /** Picks one more, or lets it go. */
    void toggle(Collection<JsonObject> keys) {
        if (keys.stream().allMatch(all::contains)) {
            keys.forEach(all::remove);
            if (!all.contains(last)) last = all.isEmpty() ? null : all.iterator().next();
        } else keys.forEach(this::add);
    }

    /** Exactly these and nothing else. */
    boolean are(Collection<JsonObject> keys) {
        return keys.size() == all.size() && all.containsAll(keys);
    }

    /** Track and number of each, in the order of the scene. */
    List<int[]> places(JsonObject scene) {
        List<int[]> out = new ArrayList<>();
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (int k = 0; k < SceneKeys.keys(scene, t).size(); k++)
                if (all.contains(SceneKeys.key(scene, t, k))) out.add(new int[] {t, k});
        return out;
    }

    /** Where the last one is, or -1, -1. */
    int[] place(JsonObject scene) {
        for (int t = 0; last != null && t < SceneKeys.tracks(scene).size(); t++)
            for (int k = 0; k < SceneKeys.keys(scene, t).size(); k++)
                if (SceneKeys.key(scene, t, k) == last) return new int[] {t, k};
        return new int[] {-1, -1};
    }

    /** The scene is another one after an undo: the keys at the same places are picked. */
    void at(JsonObject scene, List<int[]> places) {
        clear();
        for (int[] p : places) add(SceneKeys.find(scene, p[0], p[1]));
    }

    /** Lets go of what is not in the scene any more. */
    void refresh(JsonObject scene) {
        Set<JsonObject> there = StepNotes.keys(scene);
        all.removeIf(k -> !there.contains(k));
        if (last != null && !there.contains(last)) last = all.isEmpty() ? null : all.iterator().next();
    }
}
