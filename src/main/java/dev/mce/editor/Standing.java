package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Makes a scene one that goes on by itself in the world (D76): it gets a place and loses what only a film has. */
final class Standing {
    private Standing() {}

    static boolean is(DocTree tree) {
        return tree.doc.has("always") && tree.doc.get("always").getAsBoolean();
    }

    /** @return the name of its place, which has to be set in the world */
    static String make(DocTree tree) {
        JsonObject d = tree.doc;
        String path = tree.id.substring(tree.id.indexOf(':') + 1);
        if (!d.has("anchor")) d.addProperty("anchor", path.replaceAll("[^a-z0-9_]", "_"));
        d.addProperty("always", true);
        for (String film : new String[] {"letterbox", "skippable", "mode", "perspective", "next"}) d.remove(film);
        if (d.get("tracks") instanceof JsonArray all) {
            JsonArray left = new JsonArray();
            for (JsonElement t : all) if (!untouched(tree, t.getAsJsonObject())) left.add(t);
            d.add("tracks", left);
        }
        tree.dirty = true;
        return d.get("anchor").getAsString();
    }

    /** The line of words a new scene begins with, while nothing is written in it. */
    private static boolean untouched(DocTree tree, JsonObject track) {
        if (!track.get("type").getAsString().equals("subtitle")) return false;
        JsonArray keys = track.getAsJsonArray("keys");
        return keys.isEmpty()
                || keys.size() == 1
                        && "..."
                                .equals(tree.text.get(keys.get(0)
                                        .getAsJsonObject()
                                        .get("text")
                                        .getAsString()));
    }
}
