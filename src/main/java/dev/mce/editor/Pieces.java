package dev.mce.editor;

import static dev.mce.editor.ActionPieces.ACTIONS;
import static dev.mce.editor.Piece.p;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.resources.language.I18n;

/**
 * Ready pieces the editor offers (D20): optional fields for an object and new elements for a list.
 * In the snippets {@code @npc}, {@code @quest} and so on become an existing id, {@code @text} a new
 * text key and {@code @id} an id not used yet. Single quotes stand for double ones. Tests check them all.
 */
final class Pieces {
    /** Ready conditions; {@link Conditions} says them in words. */
    static final List<Piece> CONDITIONS = condition("if");

    static List<Piece> condition(String field) {
        return ConditionPieces.of(field);
    }

    private static final Map<String, List<Piece>> ELEMENTS = Map.ofEntries(
            Map.entry("nodes", NodePieces.ALL),
            Map.entry("instead", List.of(NodePieces.OTHER)),
            Map.entry("names", CampPieces.TIES),
            Map.entry("forget", List.of(p("value", "'@variable'"))),
            Map.entry("wears", List.of(p("wear_item", "'minecraft:iron_helmet'"))),
            Map.entry("pages", List.of(p("page", "'@text'"))),
            Map.entry("options", NodePieces.OPTIONS),
            Map.entry("cases", condition("if").stream()
                            .map(c -> p(c.label(), "{'if':" + c.json() + ",'next':'end'}"))
                            .toList()),
            Map.entry("events", PropPieces.EVENTS),
            Map.entry("layers", EffectPieces.LAYERS),
            Map.entry("poses", List.of(p("pose", "{'t':0,'rot':{'right_arm':[-90,0,0]}}"))),
            Map.entry("tracks", ScenePieces.TRACKS),
            Map.entry("actors", ScenePieces.ACTORS),
            Map.entry("props", PropPieces.PROPS),
            Map.entry("hover", PropPieces.HOVER),
            Map.entry("barks", List.of(p("bark", "{'text':'@text'}"))),
            Map.entry("day", List.of(NpcPieces.HOUR)),
            Map.entry("talks", NpcPieces.TALKS),
            Map.entry("looks", NpcPieces.LOOKS),
            Map.entry("reacts", ReactPieces.REACTS),
            Map.entry("speech", ChatPieces.LINES),
            Map.entry("acts", CuePieces.ALL),
            Map.entry("calls", NodePieces.WORDS),
            Map.entry("says", ReactPieces.SAYS),
            Map.entry(
                    "variables",
                    List.of(
                            p("bool", "{'id':'@newid','type':'bool','scope':'player','default':false,'flag':true}"),
                            p("int", "{'id':'@newid','type':'int','scope':'player','default':0}"),
                            p("string", "{'id':'@newid','type':'string','scope':'player','default':''}"),
                            p(
                                    "enum",
                                    "{'id':'@newid','type':'enum','scope':'player','default':'one','values':['one','two']}"))));

    private static final Map<String, List<Piece>> FIELDS = Map.ofEntries(
            Map.entry(
                    "doc:quest",
                    Piece.join(
                            List.of(
                                    p("giver", "'@npc'"),
                                    p("description", "'@text'"),
                                    p("rewards", "[{'item':'mce:fragment','count':1}]"),
                                    p("sequential", "false"),
                                    p("onComplete", "[{'type':'message','text':'@text'}]"),
                                    p("onFail", "[{'type':'message','text':'@text'}]"),
                                    p("next", "'@quest'"),
                                    p("scope", "'world'")),
                            condition("failIf"))),
            Map.entry("doc:dialogue", List.of(p("participants", "['@npc']"), p("settings", "{'presentation':'hud'}"))),
            Map.entry(
                    "night",
                    Piece.join(
                            List.of(
                                    p("wakes", "true"),
                                    p("chance", "50"),
                                    p("do", "[{'type':'message','text':'@text'}]")),
                            condition("require"))),
            Map.entry("doc:trigger", Piece.join(TriggerPieces.FIELDS, condition("require"))),
            Map.entry(
                    "doc:scene",
                    Piece.join(
                            List.of(
                                    p("anchor", "'@anchor'"),
                                    p("actors", "[{'id':'actor_1','npc':'@npc','spawn':[2,0,0]}]"),
                                    p("props", "[{'id':'thing_1','item':'minecraft:iron_sword'}]"),
                                    p("stays", "true"), p("letterbox", "0.1"),
                                    p("skippable", "false"),
                                    p("mode", "'per_player'"),
                                    p("reach", "scene_reach", "160"),
                                    p("perspective", "'first'"),
                                    p("others", "'hide'"),
                                    p("ownHands", "true"),
                                    p("restoreWorld", "false"),
                                    p("next", "'@scene'"),
                                    p("always", "true")),
                            condition("when"))),
            Map.entry(
                    "variable",
                    List.of(
                            p("min", "0"),
                            p("max", "10"),
                            p("flag", "variable_flag", "true"),
                            p("values", "['one','two']"),
                            p("quest", "'@quest'"))));

    private Pieces() {}

    /** New elements for the list at {@code path}; empty if the list has no ready pieces. */
    static List<Piece> elements(DocTree tree, String path) {
        return known(tree, path).stream().filter(p -> dev.mce.core.Ready.plays(p.json())).toList();
    }

    private static List<Piece> known(DocTree tree, String path) {
        List<Piece> mine = RolePieces.elements(tree, path);
        if (mine == null) mine = FolkPieces.elements(tree, path);
        if (mine != null) return mine;
        String list = path.substring(path.lastIndexOf('.') + 1);
        if (path.matches("nodes\\[\\d+]\\.says")) return NodePieces.WORDS;
        if (list.equals("keys") && tree.kind.equals("animation")) return ELEMENTS.get("poses");
        if (path.matches("tracks\\[\\d+]\\.keys\\[\\d+]\\.keys")) return ControlPieces.INPUTS;
        return list.equals("keys")
                ? ScenePieces.keys(tree, path)
                : List.of(ELEMENTS, PartPieces.LISTS, ActionPieces.ITEMS).stream()
                        .map(m -> m.get(list))
                        .filter(java.util.Objects::nonNull)
                        .findFirst()
                        .orElse(ACTS.contains(list) ? ACTIONS : List.of());
    }

    /** Every optional field of a kind of object. */
    private static List<Piece> all(String context) {
        List<Piece> out = new ArrayList<>(FIELDS.getOrDefault(context, List.of()));
        for (var more : List.of(
                ScenePieces.FIELDS,
                ControlPieces.FIELDS,
                PropPieces.FIELDS,
                EffectPieces.FIELDS,
                ActionPieces.FIELDS,
                ConditionPieces.FIELDS,
                PartPieces.FIELDS,
                NpcPieces.FIELDS,
                CampPieces.FIELDS,
                FightPieces.FIELDS,
                FarPieces.FIELDS,
                MapPieces.FIELDS,
                ReelPieces.FIELDS,
                ComicPieces.FIELDS,
                GrowPieces.FIELDS,
                MoneyPieces.FIELDS,
                JourneyPieces.FIELDS, GroundPieces.FIELDS, ForcePieces.FIELDS, DefendPieces.FIELDS, HappeningPieces.FIELDS, MoverPieces.FIELDS, TerrainPieces.FIELDS, PowerPieces.FIELDS, HorrorPieces.FIELDS, LoosePieces.FIELDS,
                HuntPieces.FIELDS,
                UnseenPieces.FIELDS,
                GlassPieces.FIELDS,
                LensPieces.FIELDS,
                HandPieces.FIELDS,
                ErrandPieces.FIELDS,
                ReactPieces.FIELDS,
                ChatPieces.FIELDS,
                RealmPieces.FIELDS, RolePieces.FIELDS, FolkPieces.FIELDS,
                PanelPieces.FIELDS,
                InnerPieces.FIELDS,
                MovePieces.FIELDS,
                CuePieces.FIELDS,
                NodePieces.FIELDS)) out.addAll(more.getOrDefault(context, List.of()));
        return out;
    }

    /** Whether a field may be taken away. */
    static boolean optional(String context, String name) {
        return all(context).stream().anyMatch(p -> p.name().equals(name));
    }

    /** Optional fields the object does not have yet. */
    static List<Piece> fields(DocTree tree, DocTree.Row r) {
        JsonObject o = r.value().getAsJsonObject();
        return all(context(tree, r.path(), o)).stream()
                .filter(x -> !o.has(x.name()) && (!tree.kind.equals("project") || !r.path().isEmpty() || dev.mce.core.Ready.rule(x.name())))
                .filter(x -> ControlPieces.fits(o, x.name()) && CuePieces.open(o, x.name()))
                .filter(x -> !x.name().equals("values") || o.has("values"))
                .filter(x -> !x.name().equals("min") && !x.name().equals("max") || isNumber(o))
                .toList();
    }

    /** Another kind of the same thing drops what means nothing for it. */
    static void fit(DocTree tree, DocTree.Row changed) {
        if (tree.kind.equals("trigger") && changed.path().equals("when")) TriggerPieces.fit(tree);
        if ("act".equals(changed.key()) && CuePieces.is(changed.path().replaceAll("\\.act$", "")))
            CuePieces.fit(changed.parent().getAsJsonObject());
    }

    private static boolean isNumber(JsonObject variable) {
        return variable.has("type") && variable.get("type").getAsString().matches("int|float");
    }

    /** Lists named after what is in them. */
    private static final Set<String> PLURAL = Set.of(
            ("chapters endings options barks variables links claims subjects traces mirrors crystals visions cures harms packs contacts places rounds wants steps reacts swaps waves foes stages")
                    .split(" "));

    /** Lists of what happens. */
    private static final Set<String> ACTS = Set.of(
            ("actions do revived right wrong then else found solved won lost again full healed empty hungry slept missed can caught first enter onComplete onFail consequences taken refused other last heard noticed joined fine once back fell entered hit broken used")
                    .split(" "));

    /** What kind of object lives at a path: doc:npc, node:line, option, objective, ... */
    static String context(DocTree tree, String path, JsonObject o) {
        if (o.has("fn")) return "fn:" + o.get("fn").getAsString();
        if (path.isEmpty()) return "doc:" + tree.kind;
        String role = tree.kind.equals("role") ? RolePieces.context(path) : null;
        if (role == null) role = FolkPieces.context(tree, path);
        if (role != null) return role;
        if (path.matches(Form.MODEL) && o.has("kind"))
            return o.get("kind").getAsString().equals("player") ? "model" : "model:geckolib";
        if (tree.kind.equals("scene") && (path.endsWith(".then") || path.endsWith(".else"))) return "outcome";
        if (path.endsWith(".vote")) return "vote";
        if (path.matches(".*stages\\[\\d+]\\.goal")) return "shared_goal";
        if (path.endsWith(".clock")) return "sky_clock";
        if (path.equals("model.face")) return "face";
        if (tree.kind.equals("project") && path.equals("face")) return "mien";
        if (tree.kind.equals("project") && path.matches(Form.STORY_REF)) return "start";
        if (path.matches("senses\\.(suspect|spot|lose|caught)")) return "reaction";
        if (path.matches("tracks\\[\\d+]\\.keys\\[\\d+]\\.keys\\[\\d+]")) return "input";
        if (path.matches("patrol|interaction|lookAt|settings|flies|titles|senses|routine|moves")) return path;
        if (path.equals("bond") && tree.kind.equals("npc")) return "ties";
        if (path.matches("(props\\[\\d+]\\.)?light")) return "light";
        if (path.matches("props\\[\\d+]\\.target")) return "struck";
        if (path.equals("rest") && tree.kind.equals("animation")) return "anim_rest";
        if (path.endsWith(".look")) return "wall_look";
        if (path.endsWith(".from")) return "beam_from";
        if (path.endsWith(".marker")) return "marker";
        if (!path.endsWith("]")) return "";
        String list = path.substring(path.lastIndexOf('.') + 1, path.lastIndexOf('['));
        if (list.equals("hidden")) return list;
        if (PLURAL.contains(list)) return list.substring(0, list.length() - 1);
        if (ACTS.contains(list))
            return "action:" + (o.has("type") ? o.get("type").getAsString() : "");
        return switch (list) {
            case "nodes" -> "node:" + (o.has("type") ? o.get("type").getAsString() : "");
            case "cases" -> "case";
            case "lines" -> "credit";
            case "instead" -> "other_words";
            case "names" -> "tie";
            case "speech" -> "chat_line";
            case "acts" -> "cue";
            case "panels" -> "panel";
            case "skills" -> "skill";
            case "gives" -> "gift";
            case "deeds" -> "deed";
            case "kinds" -> "memory_kind";
            case "words" -> "comic_words";
            case "day" -> "hour";
            case "changes" -> "realm_change";
            case "parts" -> "drawn:" + PanelPieces.kind(o);
            case "talks" -> "npc_talk";
            case "looks" -> "npc_look";
            case "night" -> "night";
            case "chances" -> "chance";
            case "stops" -> "mover_stop";
            case "goods" -> "ware";
            case "sizes" -> "sized";
            case "belts" -> "girdle";
            case "cast" -> "hero";
            case "with" -> "fellow";
            case "people" -> "guest";
            case "items" -> "thing";
            case "phases" -> "phase";
            case "moves" -> "blow";
            case "tags" -> "tag";
            case "details" -> "detail";
            case "rewards" -> "reward:" + (o.has("item") ? "item" : o.has("xp") ? "xp" : "set");
            case "objectives" -> "objective:" + (o.has("kind") ? o.get("kind").getAsString() : "");
            case "tracks" -> "track";
            case "layers" -> "layer";
            case "actors" -> "scene_actor";
            case "props" -> "scene_prop";
            case "hover" -> "lean";
            case "events" -> "anim_event";
            case "keys" -> {
                if (tree.kind.equals("animation")) yield "anim_key";
                yield "key:" + (o.has("action") ? o.get("action").getAsString() : ScenePieces.trackType(tree, path));
            }
            default -> "";
        };
    }

    /** The snippet with every {@code @} marker filled in. {@code siblings} is the list it goes into, or null. */
    static JsonElement make(Piece piece, DocTree tree, Suggest.Known known, JsonArray siblings) {
        JsonElement made =
                fill(JsonParser.parseString(piece.json()), piece.name(), piece.name(), tree, known, siblings);
        if (siblings != null
                && !siblings.isEmpty()
                && made.isJsonObject()
                && made.getAsJsonObject().has("t")) {
            // a new key comes a second after the last one
            JsonObject last = siblings.get(siblings.size() - 1).getAsJsonObject();
            made.getAsJsonObject().addProperty("t", SceneKeys.number(last, "t") + 20);
        }
        return made;
    }

    private static JsonElement fill(
            JsonElement e, String field, String base, DocTree tree, Suggest.Known known, JsonArray siblings) {
        if (e.isJsonObject()) {
            for (var x : e.getAsJsonObject().entrySet())
                x.setValue(fill(x.getValue(), x.getKey(), base, tree, known, siblings));
            return e;
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) a.set(i, fill(a.get(i), field, base, tree, known, siblings));
            return a;
        }
        if (!e.getAsJsonPrimitive().isString()) return e;
        String s = e.getAsString();
        int at = s.indexOf('@');
        if (at < 0) return e;
        String marker = s.substring(at + 1);
        String value = switch (marker) {
            case "text" -> tree.newKey(Templates.TEXT_FIELDS.contains(field) ? field : "text", "...");
            case String s2 when s2.startsWith("say_") -> tree.newKey("text", Templates.first(s2.substring(4), "..."));
            case String s2 when s2.startsWith("like_") -> tree.newKey("text", I18n.get(s2.substring(5)));
            case "id" -> freeId(siblings, base + "_");
            case "actor" -> actor(tree, known);
            case "other_npc" -> another(tree.ns, known);
            case "turn_npc" -> turn(tree.ns, siblings, known);
            case "prop" -> PropPieces.first(tree);
            case "spawned" -> NodePieces.first(tree);
            case "checkpoint" -> checkpoint(tree);
            case "newid" -> freeId(siblings, tree.ns + ":" + base + "_");
            case String s2 when s2.equals("npc") && tree.kind.equals(s2) -> tree.id;
            case "npc" -> known.near().orElseGet(() -> reference("npc", tree.ns, known));
            default -> reference(marker, tree.ns, known);
        };
        return new JsonPrimitive(s.substring(0, at) + value);
    }

    /** The first actor of a scene; a scene without actors gets one, so its track has somebody to move. */
    private static String actor(DocTree tree, Suggest.Known known) {
        if (!tree.doc.has("actors")) tree.doc.add("actors", new JsonArray());
        JsonArray actors = tree.doc.getAsJsonArray("actors");
        if (actors.isEmpty()) actors.add(make(ScenePieces.ACTORS.get(0), tree, known, actors));
        return actors.get(0).getAsJsonObject().get("id").getAsString();
    }

    /** The first checkpoint of a scene; a scene without one gets one at its end, so the jump lands somewhere. */
    private static String checkpoint(DocTree tree) {
        List<Suggest.Option> all = Suggest.checkpoints(tree);
        if (!all.isEmpty()) return all.get(0).value();
        int track = SceneKeys.find(tree.doc, "event");
        if (track < 0) {
            SceneKeys.tracks(tree.doc).add(JsonParser.parseString("{\"type\":\"event\",\"keys\":[]}"));
            track = SceneKeys.tracks(tree.doc).size() - 1;
        }
        JsonObject k = new JsonObject();
        k.addProperty("t", SceneKeys.duration(tree.doc));
        k.addProperty("action", "checkpoint");
        k.addProperty("name", "end");
        SceneKeys.put(tree.doc, track, k);
        return "end";
    }

    private static String freeId(JsonArray siblings, String prefix) {
        Set<String> used = new HashSet<>();
        if (siblings != null) {
            siblings.forEach(x -> {
                if (x.isJsonPrimitive()) used.add(x.getAsString());
                if (x.isJsonObject() && x.getAsJsonObject().has("id"))
                    used.add(x.getAsJsonObject().get("id").getAsString());
            });
        }
        int n = 1;
        while (used.contains(prefix + n)) n++;
        return prefix + n;
    }

    /** Somebody else than the first character of the story, if there is one. */
    private static String another(String ns, Suggest.Known known) {
        String first = reference("npc", ns, known);
        for (Suggest.Option o : known.of("npc"))
            if (o.value().startsWith(ns + ":") && !o.value().equals(first)) return o.value();
        return first;
    }

    /** Whoever has not said the last line. */
    private static String turn(String ns, JsonArray lines, Suggest.Known known) {
        String last = "";
        for (int i = lines == null ? -1 : lines.size() - 1; i >= 0; i--) {
            String who = lines.get(i).getAsJsonObject().get("npc").getAsString();
            if (last.isEmpty()) last = who;
            else if (!who.equals(last)) return who;
        }
        String first = reference("npc", ns, known);
        return first.equals(last) ? another(ns, known) : first;
    }

    /** An existing id, preferably from the same story, or a made-up one the author can create. */
    private static String reference(String what, String ns, Suggest.Known known) {
        List<Suggest.Option> all = known.of(what);
        for (Suggest.Option o : all) if (o.value().startsWith(ns + ":")) return o.value();
        if (what.equals("anchor"))
            return all.isEmpty() ? "my_place" : all.getFirst().value();
        if (what.equals("build"))
            return ns + ":" + dev.mce.runtime.story.Builds.DIR + "my_place" + dev.mce.runtime.story.Builds.END;
        return ns + ":my_" + what;
    }
}
