package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.language.I18n;

/** The values of a form as the author reads them: names of characters and items, seconds, plain words (D53). */
final class FormValues {
    private static final Set<String> TICKS = Set.of(
            "t",
            "ticks",
            "cooldown",
            "timeout",
            "wait",
            "notice",
            "forget",
            "blend",
            "fade",
            "duration",
            "length",
            "after",
            "hold",
            "into",
            "fadeIn",
            "fadeOut");
    /** What tells one of a list from another. */
    private static final String[] GIST = {
        "at",
        "id",
        "title",
        "text",
        "npc",
        "speaker",
        "item",
        "quest",
        "scene",
        "dialogue",
        "note",
        "realm",
        "role",
        "folk",
        "panel",
        "of",
        "var",
        "set",
        "sound",
        "anim",
        "block",
        "entity",
        "function",
        "xp",
        "count"
    };

    private final DocTree tree;
    private final Suggest.Known known;
    private final Map<String, String> names = new HashMap<>();

    FormValues(DocTree tree, Suggest.Known known) {
        this.tree = tree;
        this.known = known;
    }

    private static final java.util.Set<String> DOCS =
            java.util.Set.of("npc", "dialogue", "scene", "quest", "trigger", "note", "effect", "realm", "role", "folk", "panel");

    /** It names a document that is not there any more. */
    boolean gone(DocTree.Row r) {
        if (!r.value().isJsonPrimitive() || !r.value().getAsJsonPrimitive().isString()) return false;
        String id = r.value().getAsString(), source = id.indexOf(':') < 0 ? "" : Suggest.source(tree, r);
        if (!DOCS.contains(source) || id.startsWith("mce:") || id.equals(tree.id)) return false;
        return gone.computeIfAbsent(source + " " + id, k -> {
            var all = known.of(source);
            return !all.isEmpty() && all.stream().noneMatch(o -> o.value().equals(id));
        });
    }

    private final Map<String, Boolean> gone = new java.util.HashMap<>();

    /** A new name may have come from the server. */
    void forget() {
        gone.clear();
        names.clear();
    }

    /** Whole ticks are shown and written in seconds. */
    static boolean seconds(DocTree.Row r) {
        return r.key() != null
                && (TICKS.contains(r.key())
                        || r.key().matches("in|out") && action(r).equals("fade")
                        || r.key().equals("from") && r.path().startsWith("tracks["))
                && r.value().isJsonPrimitive()
                && r.value().getAsJsonPrimitive().isNumber();
    }

    private static String action(DocTree.Row r) {
        return r.parent() instanceof JsonObject o && o.has("action") ? o.get("action").getAsString() : "";
    }

    /** An hour of the clock. */
    static boolean hour(DocTree.Row r) {
        if (r.key() == null || !r.value().isJsonPrimitive() || !r.parent().isJsonObject()) return false;
        if (!r.value().getAsJsonPrimitive().isNumber()) return false;
        JsonObject o = r.parent().getAsJsonObject();
        String type = o.has("type")
                ? o.get("type").getAsString()
                : o.has("fn") ? o.get("fn").getAsString() : "";
        return r.key().equals("at") && r.path().contains("day[")
                || r.key().matches("from|to") && type.matches("time|loop|hour")
                || r.key().equals("hour")
                        && (r.path().equals("hour") || r.path().contains("night["))
                || r.key().equals("hour") && type.equals("skip")
                || r.path().matches("routine\\.(begins|ends)")
                || r.key().matches("hour|until") && type.equals("camp");
    }

    static String number(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v).replaceAll("\\.?0+$", "");
        return s.equals("-0") ? "0" : s;
    }

    /** What an id is called; an id nobody has named loses the name of its own story. */
    String name(String source, String id) {
        if (source.equals("build")) return find(source, id); // it may have been saved a moment ago
        String known = names.get(source + " " + id);
        if (known == null) names.put(source + " " + id, known = find(source, id));
        return known;
    }

    private String find(String source, String id) {
        if (source.equals("npc") && id.equals(Cast.THEM)) return TalkWords.them();
        if (source.startsWith("tie ") || source.startsWith("standing ")) return step(known.of(source), Double.parseDouble(id), id);
        if (!source.equals("variable") && !source.equals("anchor"))
            for (Suggest.Option o : known.of(source))
                if (o.value().equals(id) && !o.label().isBlank()) return o.label();
        if (id.equals(tree.ns + ":my_" + source)) return I18n.get("mce.editor.offer"); // what a new part comes with
        String own = tree.id.substring(tree.id.indexOf(':') + 1).replace('/', '_');
        if (source.equals("anchor") && id.equals(own)) return I18n.get("mce.editor.own_place");
        if (source.equals("build")) return I18n.get("mce.editor.no_place");
        if (id.startsWith(tree.ns + ":")) return id.substring(tree.ns.length() + 1);
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    /** The last step that begins at so much or before it. */
    private static String step(List<Suggest.Option> steps, double much, String none) {
        String best = none;
        for (Suggest.Option o : steps) if (Double.parseDouble(o.value()) <= much) best = o.label();
        return best;
    }

    String condition(JsonElement c) {
        return Conditions.say(c, this::name);
    }

    String text(DocTree.Row r) {
        JsonElement v = r.value();
        if (DocTree.isTextKey(v)) return tree.text.getOrDefault(v.getAsString(), "");
        if (DocTree.numbers(v) && "drawing".equals(r.key())) return I18n.get("mce.editor.drawn");
        if (DocTree.numbers(v)) {
            List<String> all = new ArrayList<>();
            v.getAsJsonArray().forEach(n -> all.add(number(n.getAsDouble())));
            boolean ahead = "pos".equals(r.key()) && !tree.kind.equals("scene") && all.size() == 3
                    && all.get(0).equals("0") && all.get(1).equals("0") && !all.get(2).startsWith("-") && !all.get(2).equals("0")
                    && !r.parent().getAsJsonObject().has("anchor");
            return ahead ? I18n.get("mce.editor.ahead", all.get(2)) : String.join(", ", all);
        }
        if (!v.isJsonPrimitive()) return v.toString();
        if (seconds(r)) return number(v.getAsDouble() / 20) + " " + I18n.get("mce.editor.key.seconds");
        if (hour(r)) return EditorText.clock(v.getAsDouble());
        if (v.getAsJsonPrimitive().isNumber()) return tie(r, number(v.getAsDouble()));
        String s = v.getAsString(), source = Suggest.source(tree, r);
        if (source.equals("node")) return node(s);
        if (tree.kind.equals("panel") && "of".equals(r.key()) && s.contains(":")) return name("variable", s);
        if (Cast.mine(tree, r) && s.contains(":")) return name("npc", s);
        if (GrowPieces.mine(r) && r.key().equals("kind")) return GrowPieces.word(tree, s);
        return source.isEmpty() ? EditorText.value(EditorText.field(tree, r), s) : name(source, s);
    }

    /** How close somebody has to be: the number with the name of its step (D176). */
    private String tie(DocTree.Row r, String much) {
        String npc = r.key() == null && r.parent().isJsonArray() ? Conditions.bond(r.parent().getAsJsonArray()) : "";
        if (npc.isEmpty()) return much;
        String called = name("tie " + npc, much);
        return called.equals(much) ? much : called + " (" + much + ")";
    }

    /** A node is known by its words. */
    private String node(String id) {
        for (Suggest.Option o : EditorText.named("type", NodePieces.nodes(tree)))
            if (o.value().equals(id)) return o.label().isBlank() ? id : o.label();
        return id;
    }

    /** Text to start typing from. */
    String typed(DocTree.Row r) {
        return seconds(r) ? number(r.value().getAsDouble() / 20) : tree.editText(r);
    }

    /** What is seen of one of a list when it is folded. */
    String gist(JsonObject o, String path) {
        List<String> all = new ArrayList<>();
        for (String k : GIST) {
            if (!o.has(k) || !o.get(k).isJsonPrimitive()) continue;
            if (k.equals("at") && !path.contains("day[")) continue;
            if (k.equals("id") && !tree.kind.equals("variables")) continue;
            all.add(text(new DocTree.Row(path + "." + k, 0, o.get(k), o, k, -1)));
        }
        if (Suggest.text(o, "type").equals("mover")) all.clear(); // its sound and speed say nothing about it
        if (Asks.has(o)) Asks.gist(o).ifPresent(all::add);
        if (o.has("if")) all.add(0, condition(o.get("if")));
        if (o.has("require") && path.matches("(talks|looks)\\[.*")) all.add(condition(o.get("require")));
        return String.join(" - ", all).replace('\n', ' ');
    }

    static Integer color(DocTree.Row r) {
        if (!r.value().isJsonPrimitive() || !r.value().getAsString().matches("#[0-9a-fA-F]{6}")) return null;
        return Ui.solid(Integer.parseInt(r.value().getAsString().substring(1), 16));
    }

    /** What {@code look} may be for something that is not a look of the whole picture; null when it is one. */
    static String looks(String type) {
        return switch (type) {
            case "belt" -> "glass rail game none";
            case "code" -> "rings typewriter abacus";
            case "boss" -> "blade horns banner line";
            case "map" -> "mist table paper night";
            case "growth" -> "wing window jug own";
            case "duel" -> "moon plain";
            case "board" -> "rain cabin candles";
            case "shop" -> "wagon hold jars";
            case "skip" -> "dark";
            default -> null;
        };
    }
}
