package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/** One part of a story leads to the next (D137): writes that into the first of them, in the way its kind does it. */
final class Chain {
    private Chain() {}

    /** What can come after a document of this kind. */
    static List<String> after(String kind) {
        return switch (kind) {
            case "trigger", "dialogue", "scene" -> List.of("play", "dialogue", "quest", "scene", "note", "realm", "role", "folk", "panel");
            case "quest" -> List.of("play", "dialogue", "quest", "scene", "note", "realm", "role", "folk", "panel", "trigger");
            case "npc" -> List.of("dialogue");
            default -> List.of();
        };
    }

    /** After a quest an event waits for it; it is the event that is changed then. */
    static boolean waits(String from, String to) {
        return from.equals("quest") && to.equals("trigger");
    }

    static JsonObject condition(String quest) {
        JsonObject fn = new JsonObject();
        fn.addProperty("fn", "quest_state");
        fn.addProperty("id", quest);
        JsonArray args = new JsonArray();
        args.add(fn);
        args.add("completed");
        JsonObject out = new JsonObject();
        out.addProperty("op", "==");
        out.add("args", args);
        return out;
    }

    /** Starts {@code id} from the document. */
    static void link(String from, JsonObject doc, String to, String id) {
        switch (from) {
            case "trigger" -> list(doc, "actions").add(action(to, id));
            case "npc" -> doc.addProperty("dialogue", id);
            case "quest" -> {
                if (to.equals("quest") && !doc.has("next")) doc.addProperty("next", id);
                else list(doc, "onComplete").add(action(to, id));
            }
            case "scene" -> {
                if (to.equals("scene")) doc.addProperty("next", id);
                else scene(doc, action(to, id));
            }
            case "dialogue" -> dialogue(doc, to, id);
            default -> throw new IllegalArgumentException(from);
        }
    }

    /** Does something when the document is over. */
    static void does(String from, JsonObject doc, JsonObject action) {
        switch (from) {
            case "trigger" -> list(doc, "actions").add(action);
            case "quest" -> list(doc, "onComplete").add(action);
            case "scene" -> scene(doc, action);
            case "dialogue" -> {
                JsonObject node = new JsonObject();
                node.addProperty("type", "do");
                JsonArray all = new JsonArray();
                all.add(action);
                node.add("do", all);
                dialogue(doc, node);
            }
            default -> throw new IllegalArgumentException(from);
        }
    }

    private static JsonObject action(String to, String id) {
        JsonObject o = new JsonObject();
        o.addProperty("type", to);
        o.addProperty(to, id);
        if (to.equals("quest")) o.addProperty("action", "start");
        if (to.equals("realm")) o.addProperty("be", "open");
        if (to.equals("folk")) {
            o.addProperty("type", "standing");
            o.addProperty("add", 10);
        }
        return o;
    }

    private static JsonArray list(JsonObject o, String name) {
        if (!o.has(name)) o.add(name, new JsonArray());
        return o.getAsJsonArray(name);
    }

    /** It comes with the last moment of the scene. */
    private static void scene(JsonObject doc, JsonObject action) {
        JsonObject key = new JsonObject();
        int last = doc.has("duration") ? doc.get("duration").getAsInt() - 1 : 0;
        key.addProperty("t", Math.max(0, last));
        // not a "dialogue" key: that one is left out when the scene is skipped
        key.addProperty("action", "do");
        JsonArray all = new JsonArray();
        all.add(action);
        key.add("do", all);
        JsonArray keys = new JsonArray();
        keys.add(key);
        JsonObject track = new JsonObject();
        track.addProperty("type", "event");
        track.add("keys", keys);
        list(doc, "tracks").add(track);
    }

    /** All that went to the end goes to a new node first. */
    private static void dialogue(JsonObject doc, String to, String id) {
        JsonObject node = new JsonObject();
        if (to.equals("quest") || to.equals("scene")) {
            node.addProperty("type", to);
            node.addProperty(to, id);
            if (to.equals("quest")) node.addProperty("action", "start");
        } else {
            node.addProperty("type", "do");
            JsonArray all = new JsonArray();
            all.add(action(to, id));
            node.add("do", all);
        }
        dialogue(doc, node);
    }

    private static void dialogue(JsonObject doc, JsonObject node) {
        JsonArray nodes = list(doc, "nodes");
        String end = "";
        for (JsonElement e : nodes)
            if (e.getAsJsonObject().get("type").getAsString().equals("end"))
                end = e.getAsJsonObject().get("id").getAsString();
        String name = "then";
        for (int n = 2; taken(nodes, name); n++) name = "then" + n;
        node.addProperty("id", name);
        if (!end.isEmpty()) {
            for (JsonElement e : nodes) turn(e, end, name);
            node.addProperty("next", end);
        }
        nodes.add(node);
    }

    private static boolean taken(JsonArray nodes, String id) {
        for (JsonElement e : nodes)
            if (e.getAsJsonObject().get("id").getAsString().equals(id)) return true;
        return false;
    }

    private static final List<String> WAYS = List.of("next", "else", "timeoutNext");

    private static void turn(JsonElement e, String from, String to) {
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> turn(x, from, to));
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        for (String name : List.copyOf(o.keySet())) {
            JsonElement v = o.get(name);
            if (WAYS.contains(name) && v.isJsonPrimitive() && v.getAsString().equals(from)) o.addProperty(name, to);
            else turn(v, from, to);
        }
    }
}
