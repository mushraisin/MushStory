package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.ui.Icon;
import dev.mce.runtime.story.Builds;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Something ready that the author takes and changes (D77): documents that work together. They are made by
 * {@code tools/make_recipes.py}; "NS:ID" is the name the author gives, "@word" a text from the language files.
 */
record Recipe(String name, JsonObject body) {
    /** In the order they are shown. */
    static final List<String> ALL = List.of(
            "beginning",
            "wounded",
            "sword",
            "escape",
            "eyes",
            "things",
            "skies",
            "event",
            "giant",
            "skyship",
            "gate",
            "lift",
            "bridge",
            "secret",
            "bloom",
            "rift",
            "rebuilt",
            "skyray",
            "shield",
            "ruins",
            "village",
            "story",
            "talk",
            "evening",
            "mission",
            "bond",
            "vote",
            "rain",
            "road",
            "stall",
            "walk",
            "thoughts",
            "clue",
            "case",
            "code",
            "vault",
            "boss",
            "chase",
            "companion",
            "gift",
            "chores",
            "reactions",
            "overheard",
            "nods",
            "duel",
            "heroes",
            "roles",
            "wounds",
            "journey",
            "belt",
            "yard",
            "camp",
            "far",
            "map",
            "reel",
            "comic",
            "growth",
            "dream",
            "climb",
            "ride",
            "dive",
            "focus",
            "day",
            "loop",
            "disaster",
            "fear",
            "hunt",
            "handlight",
            "statue",
            "mirror",
            "longhall",
            "camera",
            "corridor",
            "restless",
            "watch",
            "figures",
            "chandelier",
            "cargo",
            "light");

    private static final Pattern WORDS = Pattern.compile("\"@(\\w+)\"");

    String group() {
        return body.get("group").getAsString();
    }

    static Recipe load(String name) {
        var in = Recipe.class.getResourceAsStream("/assets/mce/recipes/" + name + ".json");
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new Recipe(name, JsonParser.parseReader(r).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Icon icon() {
        return Icon.valueOf(body.get("icon").getAsString());
    }

    /** The key of its words: "title", "about" or "done". */
    String key(String what) {
        return "mce.recipe." + name + "." + what;
    }

    private Optional<String> named(String field, String id) {
        return body.has(field) ? Optional.of(fill(body.get(field).getAsString(), id)) : Optional.empty();
    }

    /** The document that opens in the end. */
    DocTree main(List<DocTree> docs, String id) {
        return docs.stream()
                .filter(t -> t.id.equals(id) && !t.kind.equals("npc"))
                .min(java.util.Comparator.comparing(t -> !t.kind.equals("dialogue"))) // a talk goes before its cutscene
                .orElseThrow();
    }

    /** The character that is put in front of the author when all is saved. */
    Optional<String> spawn(String id) {
        return named("spawn", id);
    }

    /** The place in the world it needs. */
    Optional<String> place(String id) {
        return named("place", id);
    }

    private static String fill(String s, String id) {
        String path = id.substring(id.indexOf(':') + 1);
        return s.replace("NS:BUILD", id.substring(0, id.indexOf(':') + 1) + Builds.DIR + path + Builds.END) // what "waits" is kept as
                .replace("NS:ID", id).replace("\"ID\"", "\"" + path + "\"").replaceAll("^ID$", path);
    }

    /**
     * The documents in the order to save them. A character and their talk point at each
     * other, so such a character comes twice: first without the talk.
     */
    List<DocTree> documents(String id, UnaryOperator<String> words) {
        List<DocTree> out = new ArrayList<>(), again = new ArrayList<>();
        JsonArray docs = body.getAsJsonArray("docs");
        for (JsonElement e : docs) {
            JsonObject d = e.getAsJsonObject();
            DocTree tree =
                    new DocTree(d.get("kind").getAsString(), fill(d.get("id").getAsString(), id), new JsonObject());
            Matcher m = WORDS.matcher(fill(d.get("doc").toString(), id));
            String filled = m.replaceAll(x -> Matcher.quoteReplacement(
                    "\"" + tree.newKey(x.group(1), words.apply("mce.recipe." + name + "." + x.group(1))) + "\""));
            JsonObject doc = JsonParser.parseString(filled).getAsJsonObject();
            doc.entrySet().forEach(x -> tree.doc.add(x.getKey(), x.getValue()));
            if (tree.kind.equals("npc") && (doc.has("dialogue") || doc.has("day"))) {
                DocTree whole = new DocTree(tree.kind, tree.id, doc);
                whole.text.putAll(tree.text);
                again.add(whole);
                tree.doc.remove("dialogue");
                tree.doc.remove("day");
            }
            if (tree.kind.equals("folk") && doc.has("caught")) { // the same with what is said to a witness
                DocTree whole = new DocTree(tree.kind, tree.id, doc);
                whole.text.putAll(tree.text);
                again.add(whole);
                tree.doc.remove("caught");
            }
            out.add(tree);
        }
        out.addAll(again); // the talk has to be there before the character that starts it
        return out;
    }
}
