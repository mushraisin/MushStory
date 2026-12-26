package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;

/**
 * A scene being built in game (M7, D14). The scene is kept as JSON in the data format, so what
 * gets saved is exactly what you see; undo and redo keep up to 100 snapshots.
 */
final class SceneDraft {
    static final int HISTORY = 100;

    final ResourceLocation id;
    final String anchor;
    final AnchorFrame frame;
    final GameType previousMode;
    final Map<String, String> newText = new LinkedHashMap<>();
    JsonObject json;
    private final Deque<JsonObject> undo = new ArrayDeque<>();
    private final Deque<JsonObject> redo = new ArrayDeque<>();

    SceneDraft(ResourceLocation id, String anchor, AnchorFrame frame, GameType previousMode, JsonObject json) {
        this.id = id;
        this.anchor = anchor;
        this.frame = frame;
        this.previousMode = previousMode;
        this.json = json;
        json.addProperty("anchor", anchor);
        if (!json.has("tracks")) json.add("tracks", new JsonArray());
        if (!json.has("duration")) json.addProperty("duration", 20);
    }

    /** Call before every change. */
    void checkpoint() {
        undo.push(json.deepCopy());
        if (undo.size() > HISTORY) undo.removeLast();
        redo.clear();
    }

    boolean undo() {
        if (undo.isEmpty()) return false;
        redo.push(json);
        json = undo.pop();
        return true;
    }

    boolean redo() {
        if (redo.isEmpty()) return false;
        undo.push(json);
        json = redo.pop();
        return true;
    }

    JsonArray keys(String type) {
        for (JsonElement e : json.getAsJsonArray("tracks")) {
            JsonObject t = e.getAsJsonObject();
            if (t.get("type").getAsString().equals(type) && !t.has("target")) return t.getAsJsonArray("keys");
        }
        JsonObject t = new JsonObject();
        t.addProperty("type", type);
        t.add("keys", new JsonArray());
        json.getAsJsonArray("tracks").add(t);
        return t.getAsJsonArray("keys");
    }

    /** Last key time over all tracks, or -1 when empty. */
    int lastTime() {
        int last = -1;
        for (JsonElement e : json.getAsJsonArray("tracks")) {
            for (JsonElement k : e.getAsJsonObject().getAsJsonArray("keys")) {
                last = Math.max(last, k.getAsJsonObject().get("t").getAsInt());
            }
        }
        return last;
    }

    int lastCameraTime() {
        JsonArray cams = keys("camera");
        return cams.isEmpty()
                ? -1
                : cams.get(cams.size() - 1).getAsJsonObject().get("t").getAsInt();
    }

    /** Adds a camera key at a world eye position and rotation, stored in anchor space. */
    void addCamera(int t, double x, double y, double z, float pitch, float yaw, boolean cut, double fov) {
        V3 local = frame.toLocal(new V3(x, y, z));
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        if (cut) k.addProperty("cut", true);
        k.add("pos", vec(local.x(), local.y(), local.z()));
        k.add("rot", vec(pitch, yaw - frame.yaw(), 0));
        if (Math.abs(fov - 70) > 0.5) k.addProperty("fov", Math.round(fov));
        insert(keys("camera"), k);
        fitDuration();
    }

    void addSubtitle(int t, String key, String text, int ticks, ResourceLocation speaker) {
        JsonObject k = new JsonObject();
        k.addProperty("t", t);
        k.addProperty("text", key);
        if (speaker != null) k.addProperty("speaker", speaker.toString());
        k.addProperty("ticks", ticks);
        insert(keys("subtitle"), k);
        newText.put(key, text);
        fitDuration();
    }

    /** Removes the key with the largest time (any track). */
    boolean removeLast() {
        int last = lastTime();
        if (last < 0) return false;
        for (JsonElement e : json.getAsJsonArray("tracks")) {
            JsonArray keys = e.getAsJsonObject().getAsJsonArray("keys");
            for (int i = keys.size() - 1; i >= 0; i--) {
                if (keys.get(i).getAsJsonObject().get("t").getAsInt() == last) {
                    keys.remove(i);
                    dropEmptyTracks();
                    fitDuration();
                    return true;
                }
            }
        }
        return false;
    }

    /** Duration covers the last key plus a short tail, and subtitles to their end. */
    void fitDuration() {
        int end = Math.max(20, lastTime() + 20);
        for (JsonElement e : keys("subtitle")) {
            JsonObject k = e.getAsJsonObject();
            end = Math.max(
                    end,
                    k.get("t").getAsInt() + (k.has("ticks") ? k.get("ticks").getAsInt() : 60));
        }
        json.addProperty("duration", end);
        dropEmptyTracks();
    }

    String nextTextKey() {
        int n = 1;
        String base = "mce.story." + id.getNamespace() + "." + id.getPath().replace('/', '.') + ".";
        while (newText.containsKey(base + n) || json.toString().contains("\"" + base + n + "\"")) n++;
        return base + n;
    }

    int count(String type) {
        for (JsonElement e : json.getAsJsonArray("tracks")) {
            JsonObject t = e.getAsJsonObject();
            if (t.get("type").getAsString().equals(type))
                return t.getAsJsonArray("keys").size();
        }
        return 0;
    }

    private void dropEmptyTracks() {
        JsonArray tracks = json.getAsJsonArray("tracks");
        for (int i = tracks.size() - 1; i >= 0; i--) {
            if (tracks.get(i).getAsJsonObject().getAsJsonArray("keys").isEmpty()) tracks.remove(i);
        }
    }

    private static void insert(JsonArray keys, JsonObject key) {
        int t = key.get("t").getAsInt();
        int at = keys.size();
        while (at > 0 && keys.get(at - 1).getAsJsonObject().get("t").getAsInt() > t) at--;
        JsonArray copy = new JsonArray();
        for (int i = 0; i < keys.size(); i++) {
            if (i == at) copy.add(key);
            copy.add(keys.get(i));
        }
        if (at == keys.size()) copy.add(key);
        while (!keys.isEmpty()) keys.remove(0);
        keys.addAll(copy);
    }

    static JsonArray vec(double x, double y, double z) {
        JsonArray a = new JsonArray();
        a.add(round(x));
        a.add(round(y));
        a.add(round(z));
        return a;
    }

    private static double round(double v) {
        double r = Math.round(v * 100) / 100.0;
        return r == -0.0 ? 0.0 : r;
    }
}
