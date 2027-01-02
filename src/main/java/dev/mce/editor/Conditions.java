package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.expr.Expr;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.stream.Stream;
import net.minecraft.client.resources.language.I18n;

/**
 * Conditions in plain words (D53): a sentence for the reader, and the few things an author does to one -
 * turn it round, add one more, take one away. Nothing here knows about the screen.
 */
final class Conditions {
    private static final String IF = "mce.editor.if.";
    private static final Set<String> FIELDS = Set.of("require", "if", "seenIf", "failIf", "unlock", "when", "until");
    private static final Set<String> COMPARE = Set.of("==", "!=", ">", ">=", "<", "<=");

    private Conditions() {}

    /** Whether a field of a document holds a condition. */
    static boolean field(String name, JsonElement v) {
        return name != null
                && FIELDS.contains(name)
                && (v.isJsonObject()
                        || v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean());
    }

    static boolean turned(JsonElement c) {
        return c.isJsonObject() && c.getAsJsonObject().has("not");
    }

    /** The condition itself, without the "not" around it. */
    static JsonElement bare(JsonElement c) {
        return turned(c) ? c.getAsJsonObject().get("not") : c;
    }

    static JsonElement turn(JsonElement c) {
        if (turned(c)) return bare(c);
        JsonObject o = new JsonObject();
        o.add("not", c);
        return o;
    }

    /** "all", "any" or null for a single one. */
    static String group(JsonElement c) {
        if (!c.isJsonObject()) return null;
        for (String g : new String[] {"all", "any"}) if (c.getAsJsonObject().has(g)) return g;
        return null;
    }

    static JsonArray parts(JsonElement c) {
        return c.getAsJsonObject().getAsJsonArray(group(c));
    }

    /** One more condition; the first two become a list where all must hold. */
    static JsonElement and(JsonElement c, JsonElement more) {
        if (group(c) != null) {
            parts(c).add(more);
            return c;
        }
        JsonArray both = new JsonArray();
        both.add(c);
        both.add(more);
        JsonObject o = new JsonObject();
        o.add("all", both);
        return o;
    }

    /** Whether one of the list is enough, or all must hold. */
    static JsonElement enough(JsonElement c, boolean one) {
        JsonObject o = new JsonObject();
        o.add(one ? "any" : "all", parts(c));
        return o;
    }

    /** A list that shrank to one condition is that condition. */
    static JsonElement without(JsonElement c, int i) {
        JsonArray left = parts(c);
        left.remove(i);
        return left.size() == 1 ? left.get(0) : c;
    }

    /** {@code name} tells what an id is called: (source, id) to words. */
    static String say(JsonElement c, BinaryOperator<String> name) {
        boolean no = turned(c);
        JsonElement in = bare(c);
        String g = group(in);
        if (g != null) {
            List<String> all = new ArrayList<>();
            parts(in).forEach(x -> all.add(say(x, name)));
            return not(String.join(" " + I18n.get(IF + g) + " ", all), no);
        }
        if (!in.isJsonObject()) return I18n.get(IF + (in.getAsBoolean() != no ? "always" : "never"));
        JsonObject o = in.getAsJsonObject();
        if (o.has("fn")) return function(o, no, name);
        if (o.has("var") && o.has("op"))
            return not(compare(called(name, "variable", o, "var"), text(o, "op"), value(o.get("value"))), no);
        if (o.has("var")) return I18n.get(IF + "flag" + (no ? ".no" : ""), called(name, "variable", o, "var"));
        if (o.has("args") && COMPARE.contains(text(o, "op"))) {
            JsonArray a = o.getAsJsonArray("args");
            String hiding = hiding(a, text(o, "op"));
            if (hiding != null) return not(I18n.get(IF + hiding), no);
            return not(compare(measure(a.get(0), name), text(o, "op"), step(a, name)), no);
        }
        return not(in.toString(), no);
    }

    /** How close somebody is is said with the name of the step, not with a number (D176). */
    private static String step(JsonArray args, BinaryOperator<String> name) {
        String npc = bond(args), to = value(args.get(1));
        if (npc.isEmpty()) return to;
        String called = name.apply(npc, to);
        return called.equals(to) ? to : called;
    }

    /** Where the names of the steps are, when it is compared how close somebody is or what a group thinks; else empty. */
    static String bond(JsonArray args) {
        if (args.size() != 2 || !(args.get(0) instanceof JsonObject o)) return "";
        return switch (text(o, "fn")) {
            case "bond" -> "tie " + text(o, "npc");
            case "standing" -> "standing " + text(o, "folk");
            default -> "";
        };
    }

    /** The states of hide and seek are said as a whole (D110). */
    private static String hiding(JsonArray args, String op) {
        if (!op.equals(">=") || !args.get(0).isJsonObject()) return null;
        String of = text(args.get(0).getAsJsonObject(), "fn");
        if (of.equals("hidden") || of.equals("lit") || of.equals("lens")) return of;
        return of.equals("hunted") ? value(args.get(1)).equals("2") ? "hunter_sees" : of : null;
    }

    private static String not(String s, boolean no) {
        return no ? I18n.get(IF + "not", s) : s;
    }

    private static String function(JsonObject o, boolean no, BinaryOperator<String> name) {
        String fn = text(o, "fn"), who = called(name, "npc", o, "npc"), key = IF + fn + (no ? ".no" : "");
        return switch (fn) {
            case "knows", "seen", "together", "dead" -> I18n.get(key, who.isEmpty() ? I18n.get(IF + "somebody") : who);
            case "reached" -> I18n.get(key, called(name, "reached", o, "id"));
            case "plays" -> I18n.get(key, called(name, "hero", o, "hero"));
            case "looped" -> I18n.get(key, o.has("times") ? text(o, "times") : "1");
            case "hour" -> I18n.get(key, clock(o, "from"), clock(o, "to"));
            case "has_clue" -> I18n.get(key, text(o, "clue"));
            case "weather", "moon", "spot", "doing" -> not(I18n.get(IF + fn + "." + text(o, "is")), no);
            case "biome", "dimension", "mod", "advancement" -> I18n.get(key, called(name, fn, o, "is"));
            case "holds", "wears" -> I18n.get(key, called(name, "item_or_tag", o, "item"));
            case "stands_on", "looks_at" -> I18n.get(key, called(name, "block", o, "block"));
            case "happened" -> I18n.get(key, called(name, "trigger", o, "event"));
            case "heard" -> I18n.get(key, called(name, "dialogue", o, "dialogue"));
            case "chose" -> I18n.get(key, called(name, "answer", o, "answer"));
            case "block_at" -> I18n.get(key, place(o), called(name, "block", o, "block"));
            case "powered", "open_at", "lit_at", "player_at", "all_at" -> I18n.get(key, place(o));
            case "chest_has", "lies" -> I18n.get(key, place(o), called(name, "item_or_tag", o, "item"));
            case "npc_does" -> not(I18n.get(IF + fn + "." + text(o, "is"), who), no);
            case "npc_holds" -> I18n.get(key, who, called(name, "item_or_tag", o, "item"));
            case "npc_at" -> I18n.get(key, who, place(o));
            case "folk_news" -> I18n.get(key, called(name, "folk", o, "folk"));
            case "role_open" -> I18n.get(key, called(name, "role", o, "role"));
            case "realm_open", "realm_seen" -> I18n.get(key, called(name, "realm", o, "realm"));
            case "has_note" -> I18n.get(key, called(name, "note", o, "note"));
            case "flag", "var" -> I18n.get(IF + "flag" + (no ? ".no" : ""), called(name, "variable", o, "id"));
            case "has_item" -> I18n.get(key, called(name, "item", o, "item"), o.has("count") ? text(o, "count") : "1");
            case "objective_done" -> I18n.get(
                    key,
                    name.apply("objective " + text(o, "quest"), text(o, "objective")),
                    called(name, "quest", o, "quest"));
            default -> not(measure(o, name), no);
        };
    }

    /** What is compared: a state of a quest, a distance, how many players. */
    private static String measure(JsonElement e, BinaryOperator<String> name) {
        if (!e.isJsonObject()) return value(e);
        JsonObject o = e.getAsJsonObject();
        if (o.has("var")) return called(name, "variable", o, "var");
        return switch (text(o, "fn")) {
            case "quest_state" -> I18n.get(IF + "quest_state", called(name, "quest", o, "id"));
            case "distance_to" -> I18n.get(IF + "distance_to", EditorText.value(text(o, "target")));
            case String fn
            when fn.equals("player_count") || Expr.Level.PLAIN.contains(fn) -> I18n.get(IF + fn);
            case String fn
            when Expr.Level.ABOUT.containsKey(fn) -> {
                String about = Expr.Level.ABOUT.get(fn);
                yield I18n.get(IF + fn, called(name, about.equals("event") ? "trigger" : about, o, about));
            }
            case "growth" ->
                I18n.get(IF + "growth", text(o, "id")) + (o.has("kind") ? " (" + text(o, "kind") + ")" : "");
            case "wounds" ->
                I18n.get(IF + "wounds") + (o.has("part") ? " (" + EditorText.value("part", text(o, "part")) + ")" : "");
            default -> o.toString();
        };
    }

    private static String compare(String what, String op, String to) {
        return I18n.get(IF + "op." + op, what, to);
    }

    private static String value(JsonElement v) {
        return v == null ? "?" : v.isJsonPrimitive() ? EditorText.value("value", v.getAsString()) : v.toString();
    }

    private static String called(BinaryOperator<String> name, String source, JsonObject o, String key) {
        return o.has(key) ? name.apply(source, text(o, key)) : "";
    }

    /** What the place is called, without the numbers. */
    private static String place(JsonObject o) {
        return o.has("anchor") && !o.has("pos") ? DocWords.plain(text(o, "anchor")) : I18n.get(IF + "place");
    }

    private static String clock(JsonObject o, String key) {
        return EditorText.clock(o.has(key) ? o.get(key).getAsDouble() : key.equals("to") ? 24 : 0);
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    /** States of a quest where one is compared with something. */
    static List<Suggest.Option> values(DocTree.Row r, Suggest.Known known) {
        if (!r.path().endsWith("args[1]") || !r.parent().isJsonArray()) return List.of();
        String npc = bond(r.parent().getAsJsonArray());
        if (!npc.isEmpty()) return known.of(npc);
        JsonElement first = r.parent().getAsJsonArray().get(0);
        if (!first.isJsonObject() || !text(first.getAsJsonObject(), "fn").equals("quest_state")) return List.of();
        return Stream.of("not_started", "active", "completed", "failed")
                .map(s -> new Suggest.Option(s, ""))
                .toList();
    }
}
