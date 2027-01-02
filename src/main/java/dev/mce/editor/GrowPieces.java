package dev.mce.editor;

import static dev.mce.editor.Piece.p;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.play.GrowPicture;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Grow;
import dev.mce.data.model.GrowUsual;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.resources.language.I18n;

/** Skills of the player (D109); same notation as {@link Pieces}. */
final class GrowPieces {
    private GrowPieces() {}

    /** Own skills begin as the usual ones: to change something is easier than to begin with nothing. */
    private static final String SKILLS_OF_ALL = all(GrowUsual.SKILLS.stream()
            .map(k -> "{'id':'%s','name':'@like_%s','about':'@like_%s','item':'%s','holds':%d,'gives':%s}"
                    .formatted(
                            k.id(),
                            k.name(),
                            k.about().orElseThrow(),
                            k.item().orElseThrow(),
                            k.holds(),
                            all(k.gives().stream()
                                    .map(g -> "{'kind':'%s',%s'what':'%s','much':%s}"
                                            .formatted(
                                                    g.kind().orElseThrow(),
                                                    g.with()
                                                            .map(w -> "'with':'" + w + "',")
                                                            .orElse(""),
                                                    g.what(),
                                                    g.much()))))));

    private static final String DEEDS_OF_ALL = all(Deed.USUAL.stream()
            .map(d -> "{'id':'%s','name':'@like_%s','kind':'%s','does':'%s',%s'count':%d}"
                    .formatted(
                            d.id(),
                            d.name(),
                            d.kind(),
                            d.does().id,
                            d.of().map(o -> "'of':'" + o + "',").orElse(""),
                            d.count())));

    private static final String KINDS_OF_ALL = all(GrowUsual.KINDS.stream()
            .map(k -> "{'id':'%s','name':'@like_%s','color':'#%06x','item':'%s'}"
                    .formatted(k.id(), k.name(), k.color(), k.item())));

    private static String all(java.util.stream.Stream<String> parts) {
        return parts.collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    static final List<Piece> ACTIONS = List.of(
            p("growth", "{'type':'growth'}"),
            p("growth_own", "{'type':'growth','skills':" + SKILLS_OF_ALL + "}"),
            p("growth_open", "{'type':'growth_open'}"),
            p("memory_moth", "{'type':'memory_moth','text':'@text','kind':'wonder','anchor':'@anchor'}"),
            p("memory_moth_near", "{'type':'memory_moth','text':'@text','kind':'wonder','hops':2}"),
            p("growth_off", "{'type':'growth','on':false}"),
            p("moment_kind", "{'type':'moment','text':'@text','kind':'courage'}"));

    static final List<Piece> SKILLS =
            List.of(p("skill", "{'id':'@id','name':'@text','gives':[{'what':'speed','much':5}]}"));

    static final List<Piece> GIVES = List.of(
            p("gift", "{'what':'speed','much':5}"),
            p("gift", "gift_kind", "{'kind':'courage','what':'power','much':10}"),
            p("gift", "gift_pair", "{'kind':'courage','with':'loss','what':'second','much':1}"));

    static final List<Piece> DEEDS = List.of(
            p("deed", "{'id':'@id','name':'@text','kind':'courage','does':'kill','count':5}"),
            p("deed", "deed_moth", "{'id':'@id','name':'@text','kind':'wonder','does':'wander','count':30}"));

    static final List<Piece> KINDS =
            List.of(p("memory_kind", "{'id':'@id','name':'@text','color':'#ff7b7b','item':'minecraft:poppy'}"));

    static final Map<String, List<Piece>> FIELDS = Map.of(
            "action:growth",
            List.of(
                    p("skills", SKILLS_OF_ALL),
                    p("look", "grow_look", "'window'"),
                    p("figure", "grow_figure", "'away'"),
                    p("where", "'fire'"),
                    p("keep", "true"),
                    p("fades", "60"),
                    p("earn", "false"),
                    p("others", "true"),
                    p("deeds", DEEDS_OF_ALL),
                    p("kinds", KINDS_OF_ALL),
                    p("on", "false")),
            "action:growth_open",
            List.of(p("then", "[{'type':'message','text':'@text'}]")),
            "skill",
            List.of(
                    p("about", "'@text'"),
                    p("item", "'minecraft:book'"),
                    p("at", "skill_at", "[0.5,0.5]"),
                    p("holds", "3"),
                    p("gives", "[{'what':'speed','much':5}]"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "gift",
            List.of(p("kind", "'courage'"), p("with", "'loss'"), p("much", "5")),
            "deed",
            List.of(p("of", "'minecraft:zombie'"), p("count", "10")),
            "action:memory_moth",
            List.of(
                    p("anchor", "'@anchor'"),
                    p("hops", "2"),
                    p("lasts", "0"),
                    p("then", "[{'type':'message','text':'@text'}]")),
            "memory_kind",
            List.of(p("color", "'#7ec8ff'"), p("item", "'minecraft:amethyst_shard'")));

    // --- what can be picked ---

    static final String DOES = Arrays.stream(Deed.Does.values()).filter(d -> !d.named()).map(d -> d.id).collect(Collectors.joining(" "));

    /** What a deed can be limited to, by what is done. */
    static String of(String does) {
        return switch (does) {
            case "kill", "edge", "giant", "breed", "tame", "lose", "hit", "ride" -> "entity";
            case "mine", "harvest", "build" -> "block";
            case "target", "signal" -> does;
            case "craft", "fish", "break", "eat", "get", "use", "drop", "smelt" -> "item_or_tag";
            default -> "";
        };
    }

    /** Lines whose values come from here; another word may be written too. */
    static boolean mine(DocTree.Row r) {
        if (r.key() == null) return false;
        if (r.key().equals("what")) return r.path().contains("gives[");
        return r.key().matches("kind|with") && r.path().contains("gives[")
                || r.key().equals("kind") && (r.path().contains("deeds[") || moment(r));
    }

    private static boolean moment(DocTree.Row r) {
        return r.parent() instanceof JsonObject o
                && o.has("type")
                && o.get("type").getAsString().matches("moment|memory_moth");
    }

    /** How one of a list is called, or null when it is not about skills. */
    static String label(DocTree tree, DocTree.Row r, String context) {
        JsonObject o = r.value().getAsJsonObject();
        if (context.equals("action:moment")) return FormWords.piece(context, 0);
        if (context.matches("skill|memory_kind|deed") && o.has("name")) {
            String called = tree.text.getOrDefault(o.get("name").getAsString(), "");
            return called.isBlank() || called.equals("...") ? null : called;
        }
        if (!context.equals("gift") || !o.has("what")) return null;
        double much = o.has("much") ? o.get("much").getAsDouble() : 10;
        String gives = GrowPicture.gift(o.get("what").getAsString(), much);
        if (!o.has("kind")) return gives;
        String with = o.has("with") ? " + " + word(tree, o.get("with").getAsString()) : "";
        return word(tree, o.get("kind").getAsString()) + with + ": " + gives;
    }

    /** A kind of memories as the author has called it. */
    static String word(DocTree tree, String kind) {
        List<Suggest.Option> all = new ArrayList<>();
        find(tree, tree.doc, all);
        for (Grow.Kind k : GrowUsual.KINDS) all.add(new Suggest.Option(k.id(), I18n.get(k.name())));
        for (Suggest.Option o : all) if (o.value().equals(kind)) return o.label();
        return kind;
    }

    /** Makes the usual skills of the game own ones of this story. */
    static void own(DocTree tree, DocTree.Row growth, Suggest.Known known) {
        tree.put(growth, "skills", Pieces.make(p("skills", SKILLS_OF_ALL), tree, known, null));
    }

    static List<Suggest.Option> values(DocTree tree, DocTree.Row r) {
        List<Suggest.Option> out = new ArrayList<>();
        if (r.key().equals("what")) {
            for (String g : Grow.GIFTS) out.add(new Suggest.Option(g, GrowPicture.gift(g)));
            return out;
        }
        find(tree, tree.doc, out);
        if (out.isEmpty()) for (Grow.Kind k : GrowUsual.KINDS) out.add(new Suggest.Option(k.id(), I18n.get(k.name())));
        return out;
    }

    /** The kinds the author has made in this document. */
    private static void find(DocTree tree, JsonElement e, List<Suggest.Option> out) {
        if (e instanceof JsonArray a) a.forEach(x -> find(tree, x, out));
        if (!(e instanceof JsonObject o)) return;
        for (var x : o.entrySet()) {
            if (x.getKey().equals("kinds") && x.getValue() instanceof JsonArray a)
                for (JsonElement k : a) {
                    JsonObject kind = k.getAsJsonObject();
                    if (!kind.has("id") || !kind.has("name")) continue;
                    String name = kind.get("name").getAsString();
                    out.add(new Suggest.Option(kind.get("id").getAsString(), tree.text.getOrDefault(name, name)));
                }
            else find(tree, x.getValue(), out);
        }
    }
}
