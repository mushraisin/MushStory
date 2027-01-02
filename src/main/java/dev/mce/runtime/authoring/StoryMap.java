package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What leads to what in a story (D44). Reads the documents as JSON: a document that starts another
 * one leads to it, and one that sets a variable leads to all that ask about it.
 */
public final class StoryMap {
    /** The kinds a story is made of; the rest (animations, variables) is only used by them. */
    public static final List<String> KINDS = List.of("project", "trigger", "npc", "dialogue", "scene", "quest", "note", "realm", "role", "folk", "panel");

    /** Fields that name a document of the kind they are called like. */
    private static final Set<String> REFS = Set.of("dialogue", "scene", "quest", "note", "realm", "role", "folk", "panel");

    private static final Set<String> NODES = Set.of("next", "else", "timeoutNext"); // inside a dialogue

    /** {@code needs}: the second asks about something, the first is where it comes from. */
    public record Link(String from, String to, boolean needs, Set<String> through) {}

    private final Map<String, Link> links = new LinkedHashMap<>();
    private final Map<String, Set<String>> writes = new HashMap<>(), reads = new HashMap<>();
    private final Set<String> nodes = new LinkedHashSet<>();
    private final List<Link> ends = new ArrayList<>();
    /** What each chapter begins with. */
    private final Map<String, String> chapters = new HashMap<>();

    /** The name of a document here: its kind and id. */
    public static String node(String kind, String id) {
        return kind + " " + id;
    }

    /** All documents first, so that links to missing ones can be left out. */
    public StoryMap(Map<String, Map<String, JsonElement>> documents) {
        documents.forEach((kind, docs) -> docs.keySet().forEach(id -> nodes.add(node(kind, id))));
        documents.getOrDefault("project", Map.of()).forEach(this::chapters);
        documents.forEach((kind, docs) -> docs.forEach((id, doc) -> root(kind, node(kind, id), doc)));
        ends.forEach(
                l -> { // what only ends a quest does not begin it; it is told when nothing else is known
                    if (!links.containsKey(l.to + ">" + l.from + ">" + true)) link(l.from, l.to, true, "");
                });
        writes.forEach((var, from) ->
                reads.getOrDefault(var, Set.of()).forEach(to -> from.forEach(f -> link(f, to, true, var))));
    }

    private void chapters(String project, JsonElement doc) {
        if (!doc.isJsonObject() || !doc.getAsJsonObject().has("chapters")) return;
        for (JsonElement e : doc.getAsJsonObject().getAsJsonArray("chapters")) {
            JsonObject c = e.getAsJsonObject(), entry = c.getAsJsonObject("entry");
            String kind = entry.keySet().iterator().next();
            chapters.put(project.substring(0, project.indexOf(':') + 1) + text(c, "id"), node(kind, text(entry, kind)));
        }
    }

    public List<Link> links() {
        return new ArrayList<>(links.values());
    }

    private void link(String from, String to, boolean needs, String through) {
        if (from.equals(to) || !nodes.contains(from) || !nodes.contains(to)) return;
        Link l = links.computeIfAbsent(
                from + ">" + to + ">" + needs, k -> new Link(from, to, needs, new LinkedHashSet<>()));
        if (!through.isEmpty()) l.through.add(through);
    }

    private void root(String kind, String me, JsonElement doc) {
        if (!doc.isJsonObject()) return;
        JsonObject o = doc.getAsJsonObject();
        if (kind.equals("scene") && o.has("next")) link(me, node("scene", text(o, "next")), false, "");
        if (kind.equals("quest")) {
            if (o.has("next")) link(me, node("quest", text(o, "next")), false, "");
            if (o.has("objectives"))
                for (JsonElement e : o.getAsJsonArray("objectives")) // it sends the player to them
                if (text(e.getAsJsonObject(), "kind").matches("talk|give"))
                        link(me, node("npc", text(e.getAsJsonObject(), "npc")), false, "");
            if (o.has("giver")) link(node("npc", text(o, "giver")), me, false, "");
        }
        if (kind.equals("folk") && o.has("members"))
            for (JsonElement e : o.getAsJsonArray("members")) link(node("npc", e.getAsString()), me, false, "");
        walk(me, o);
    }

    private void walk(String me, JsonElement e) {
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> walk(me, x));
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        if (o.has("fn")) {
            asks(me, o);
            return;
        }
        boolean sets = text(o, "type").equals("set") || text(o, "action").equals("set");
        if (o.has("var"))
            (sets ? writes : reads)
                    .computeIfAbsent(text(o, "var"), k -> new LinkedHashSet<>())
                    .add(me);
        if (o.has("set"))
            writes.computeIfAbsent(text(o, "set"), k -> new LinkedHashSet<>()).add(me);
        for (String part : new String[] {"chapter", "ending"}) {
            String id = text(o, part);
            if (!id.contains(":")) continue;
            writes.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(me);
            if (chapters.containsKey(id)) link(me, chapters.get(id), false, id);
        }
        for (String kind : REFS) {
            String id = text(o, kind), does = text(o, "action");
            if (!id.contains(":")) continue;
            boolean ends = kind.equals("quest") && (does.equals("complete") || does.equals("fail"));
            if (ends) this.ends.add(new Link(me, node(kind, id), true, Set.of()));
            else link(me, node(kind, id), false, "");
        }
        for (Map.Entry<String, JsonElement> f : o.entrySet()) if (!NODES.contains(f.getKey())) walk(me, f.getValue());
    }

    private void asks(String me, JsonObject fn) {
        switch (text(fn, "fn")) {
            case "flag", "var", "reached" ->
                reads.computeIfAbsent(text(fn, "id"), k -> new LinkedHashSet<>())
                        .add(me);
            case "quest_state" -> link(node("quest", text(fn, "id")), me, true, "");
            case "objective_done" -> link(node("quest", text(fn, "quest")), me, true, text(fn, "objective"));
            case "has_note" -> link(node("note", text(fn, "note")), me, true, "");
            case "standing", "folk_news" -> link(node("folk", text(fn, "folk")), me, true, "");
            case "role_open", "role_points", "role_step" -> link(node("role", text(fn, "role")), me, true, "");
            case "realm_open", "realm_seen" -> link(node("realm", text(fn, "realm")), me, true, "");
            default -> {}
        }
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    /** The links for the editor: {@code {from, to, needs, through: [...]}}. */
    JsonArray json() {
        JsonArray out = new JsonArray();
        for (Link l : links.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("from", l.from);
            o.addProperty("to", l.to);
            o.addProperty("needs", l.needs);
            JsonArray through = new JsonArray();
            l.through.forEach(through::add);
            o.add("through", through);
            out.add(o);
        }
        return out;
    }
}
