package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

/** How a new scene begins, so that something is seen in it right away. */
final class SceneStart {
    private SceneStart() {}

    /** The hero alone; nothing is said yet. */
    static void alone(DocTree tree) {
        clear(tree);
        JsonObject shot = new JsonObject();
        shot.add("pos", SceneKeys.vec(3.5, 1.8, -2));
        shot.addProperty("target", "player");
        shoot(tree, shot);
    }

    /** Those of a talk stand before the hero, seen from the side (D150). */
    static void among(DocTree tree, List<String> cast) {
        if (cast.isEmpty()) {
            alone(tree);
            return;
        }
        clear(tree);
        int n = Math.min(cast.size(), 6);
        actor(tree, cast.get(0), SceneKeys.vec(2.4, 0, 0));
        for (int i = 1; i < n; i++) { // the others further from the camera, nobody hides behind anybody
            double x = n == 2 ? 1.2 : 1.9 - 1.6 * (i - 1) / (n - 2);
            actor(tree, cast.get(i), SceneKeys.vec(Math.round(x * 10) / 10.0, 0, i % 2 == 1 ? 1.8 : 2.4));
        }
        JsonObject shot = new JsonObject();
        shot.add("pos", SceneKeys.vec(1.2, 1.7, -3.8));
        shot.add("rot", SceneKeys.vec(4, 90, 0));
        shoot(tree, shot);
    }

    private static void clear(DocTree tree) {
        tree.doc.add("tracks", new JsonArray());
        String name = tree.text.get(tree.called());
        tree.text.clear();
        tree.newKeys.clear();
        tree.changedText.clear();
        if (name != null) tree.call(name);
    }

    private static void shoot(DocTree tree, JsonObject shot) {
        SceneKeys.putCamera(tree.doc, shot);
        shot.addProperty("t", 0);
    }

    /** A character comes into a scene at a place of it and looks at the hero; where its first key is. */
    static int[] actor(DocTree tree, String npc, JsonArray at) {
        return actor(tree, npc, at, 0);
    }

    static int[] actor(DocTree tree, String npc, JsonArray at, int time) {
        if (!tree.doc.has("actors")) tree.doc.add("actors", new JsonArray());
        String base = npc.replaceAll(".*[:/]", ""), id = base;
        for (int n = 2; there(tree, id); n++) id = base + "_" + n;
        JsonObject actor = new JsonObject(), key = new JsonObject(), track = new JsonObject();
        actor.addProperty("id", id);
        actor.addProperty("npc", npc);
        actor.add("spawn", at);
        tree.doc.getAsJsonArray("actors").add(actor);
        key.add("pos", at.deepCopy());
        key.addProperty("lookAt", "player");
        JsonArray keys = new JsonArray();
        keys.add(key);
        track.addProperty("type", "actor");
        track.addProperty("target", id);
        track.add("keys", keys);
        return SceneKeys.add(tree.doc, -1, track, time);
    }

    private static boolean there(DocTree tree, String id) {
        return Suggest.bodies(tree).stream().anyMatch(b -> b.value().equals(id));
    }
}
