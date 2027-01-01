package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.Map;

/** Puts what everybody does in the picture of a talk together into one scene. */
final class TalkReel {
    private TalkReel() {}

    private static void track(JsonArray to, String type, String target, JsonArray keys) {
        if (keys.isEmpty()) return;
        JsonObject t = new JsonObject();
        t.addProperty("type", type);
        if (target != null) t.addProperty("target", target);
        t.add("keys", keys);
        to.add(t);
    }

    static JsonObject of(
            int end, Map<String, String> names, Collection<FilmBody> bodies, JsonArray subtitles, JsonArray events) {
        JsonObject out = new JsonObject();
        JsonArray actors = new JsonArray(), tracks = new JsonArray();
        int last = end;
        for (FilmBody b : bodies) last = Math.max(last, b.done());
        names.forEach((id, npc) -> {
            JsonObject a = new JsonObject();
            a.addProperty("id", id);
            a.addProperty("npc", npc);
            actors.add(a);
        });
        for (FilmBody b : bodies) {
            track(tracks, "actor", b.id, b.moves);
            track(tracks, "anim", b.id, b.anims);
            track(tracks, "anim", b.id, b.upper);
            track(tracks, "anim", b.id, b.faces);
        }
        track(tracks, "subtitle", null, subtitles);
        JsonArray sorted = new JsonArray();
        events.asList().stream()
                .sorted(java.util.Comparator.comparingInt(e -> e.getAsJsonObject().get("t").getAsInt()))
                .forEach(sorted::add);
        track(tracks, "event", null, sorted);
        out.addProperty("duration", Math.clamp(last + 20, 1, 72000));
        out.add("actors", actors);
        out.add("tracks", tracks);
        return out;
    }
}
