package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** What documents are called in the editor, in plain words (D137): the author never has to read an id. */
final class DocWords {
    private DocWords() {}

    /** The answer of the server gets a name for everything that has none of its own. */
    static void fill(JsonObject answer) {
        if (answer.has("nodes")) answer.getAsJsonArray("nodes").forEach(DocWords::name);
        if (answer.has("kinds"))
            for (JsonElement docs : answer.getAsJsonObject("kinds").asMap().values())
                docs.getAsJsonArray().forEach(DocWords::name);
    }

    private static void name(JsonElement e) {
        JsonObject d = e.getAsJsonObject();
        if (d.has("label") && !d.get("label").getAsString().isBlank()) return;
        if (d.has("says")) d.addProperty("label", "\"" + d.get("says").getAsString() + "\"");
        else if (d.has("event")) d.addProperty("label", event(d.getAsJsonObject("event")));
    }

    /** What the author sees of a document: its name, else its id without what is there for the machine. */
    static String of(JsonObject d) {
        String label = Kinds.label(d);
        return label.isBlank() ? plain(d.get("id").getAsString()) : large(label);
    }

    /** Those of the story that is written now come first; one without a name is called by its id in plain words. */
    static List<Suggest.Option> near(String story, List<Suggest.Option> all) {
        return all.stream()
                .map(o -> o.label().isBlank() ? new Suggest.Option(o.value(), plain(o.value())) : o)
                .sorted(Comparator.comparing(o -> !o.value().startsWith(story + ":")))
                .toList();
    }

    static String plain(String id) {
        return large(id.substring(id.indexOf(':') + 1).replace('_', ' ').replace("/", " - "));
    }

    /** "Sleeps till morning", "Has: Diamond", "Comes to a place: mill". */
    static String event(JsonObject e) {
        String when = e.get("when").getAsString(), out = EditorText.value("when", when);
        if (when.equals("does") && e.has("does")) out = deed(e.get("does").getAsString());
        if (when.equals("fact") && e.has("require"))
            return large(Conditions.say(
                    e.get("require"), (source, id) -> Called.of(source, id).orElseGet(() -> plain(id))));
        if (when.equals("hour")) out += ": " + e.get("hour").getAsString().replaceAll("[.]0$", "");
        if (e.has("of")) out += ": " + thing(e.get("of").getAsString());
        if (e.has("block")) out += ": " + thing(e.get("block").getAsString());
        else if (e.has("anchor")) out += ": " + e.get("anchor").getAsString().replace('_', ' ');
        return large(out);
    }

    /** What the player does, without what is counted. */
    static String deed(String does) {
        return large(EditorText.value("does", does).split(",")[0]);
    }

    private static String thing(String id) {
        ResourceLocation at = ResourceLocation.tryParse(id);
        if (at == null) return id;
        if (BuiltInRegistries.ITEM.containsKey(at))
            return BuiltInRegistries.ITEM.get(at).getDescription().getString();
        if (BuiltInRegistries.BLOCK.containsKey(at))
            return BuiltInRegistries.BLOCK.get(at).getName().getString();
        if (BuiltInRegistries.ENTITY_TYPE.containsKey(at))
            return BuiltInRegistries.ENTITY_TYPE.get(at).getDescription().getString();
        return plain(id);
    }

    static String large(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
