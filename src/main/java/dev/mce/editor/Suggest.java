package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.Enums;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Which values make sense in a line of a story document (D20): ids that exist, or a closed list. */
final class Suggest {
    record Option(String value, String label) {}

    /** Ids the game and the story know: npc, dialogue, quest, scene, variable, anchor, item, ... */
    interface Known {
        List<Option> of(String what);

        /** The character who stands nearest to the author: most likely the one that is meant. */
        default java.util.Optional<String> near() {
            return java.util.Optional.empty();
        }

        /** Makes a variable that does not exist yet. */
        default void declare(String id, String type) {}

        /** Puts an anchor where the author stands. */
        default void anchor(String name) {}

        /** A list where sounds are heard before they are taken, and a file may be brought. */
        default void sound(SuggestBox box, List<Option> all, java.util.function.Consumer<String> then) {}
    }

    private static final Set<String> DOCUMENTS =
            Set.of("npc", "dialogue", "quest", "scene", "variable", "animation", "note", "effect", "trigger", "realm", "role", "folk", "panel");
    /** Lists whose lines are shown in the picture as they are pointed at. */
    static final Set<String> SEEN = Set.of("look", "anim", "mood", "effect", "color");

    private Suggest() {}

    static List<Option> values(DocTree tree, DocTree.Row r, Known known) {
        if (r.container() || DocTree.isTextKey(r.value())) return List.of();
        if (!Conditions.values(r, known).isEmpty()) return Conditions.values(r, known);
        if ("at".equals(r.key()) && r.path().contains("day[")) return List.of(); // an hour, not a part of a body
        if (GrowPieces.mine(r)) return GrowPieces.values(tree, r);
        if (tree.kind.equals("panel") && "of".equals(r.key())) return PanelPieces.sources(known);
        if (tree.kind.equals("panel") && "back".equals(r.key())) return colors();
        if ("nameColor".equals(r.key()) || "color".equals(r.key())) return colors();
        if (one(r, "low", "middle", "high", "glow", "light") && Closed.heaven(tree, r, "sky")
                || "air".equals(r.key()) && Closed.heaven(tree, r, "planet")) return colors();
        if ("land".equals(r.key()) && Closed.heaven(tree, r, "planet")) return known.of("land");
        if (Cast.mine(tree, r)) return Cast.options(tree, r, known);
        if (tree.kind.equals("scene")) {
            boolean thing = r.path().matches("tracks\\[\\d+]\\.target")
                    && text(owner(r), "type").equals("prop");
            if (thing) return ids(tree, "props");
            boolean tie = "on".equals(r.key()) && text(owner(r), "action").isEmpty();
            boolean touch = "to".equals(r.key()) && !text(owner(r), "action").equals("jump");
            boolean effect = "on".equals(r.key()) && text(owner(r), "action").equals("effect");
            if (tie || touch || effect || one(r, "actor", "with", "who")) {
                List<Option> all = bodies(tree);
                if (!"actor".equals(r.key())) all.addAll(ids(tree, "props"));
                return all;
            }
        }
        if ("target".equals(r.key()) || "lookAt".equals(r.key()) || "on".equals(r.key()) || "spot".equals(r.key()))
            return targets(tree, r, known);
        if (tree.kind.equals("scene") && ("go".equals(r.key()) || "to".equals(r.key()))) return checkpoints(tree);
        if ("objective".equals(r.key())) return known.of("objective " + text(owner(r), "quest"));
        if (tree.kind.equals("dialogue")
                && "actor".equals(r.key())
                && text(owner(r), "type").equals("despawn")) return NodePieces.spawned(tree);
        String source = source(tree, r);
        if (source.equals("node")) return NodePieces.nodes(tree);
        if (source.equals("animation")) { // what 3D models can do, then the animations for people
            boolean person = r.path().matches("tracks\\[\\d+].*")
                    && tree.kind.equals("scene")
                    && text(SceneKeys.track(tree.doc, trackOf(r.path())), "target")
                            .equals("player");
            List<Option> all = new ArrayList<>(person ? List.of() : known.of("move"));
            all.addAll(known.of(source));
            return all;
        }
        if (!source.isEmpty()) return DOCUMENTS.contains(source) ? DocWords.near(tree.ns, known.of(source)) : known.of(source);
        List<Option> out = new ArrayList<>();
        for (String s : Closed.of(tree, r).split(" ")) if (!s.isEmpty()) out.add(new Option(s, ""));
        return out;
    }

    /** A line of a plain list has no name of its own. */
    private static boolean one(DocTree.Row r, String... keys) {
        return r.key() != null && List.of(keys).contains(r.key());
    }

    private static int trackOf(String path) {
        return Integer.parseInt(path.substring(path.indexOf('[') + 1, path.indexOf(']')));
    }

    /** Ids of the game may come from a mod the author knows better; the rest is picked. */
    static boolean free(DocTree tree, DocTree.Row r) {
        return Set.of(
                                "item",
                                "mod",
                                "advancement",
                                "item_or_tag",
                                "entity",
                                "sound",
                                "skin",
                                "particle",
                                "block",
                                "anchor",
                                "variable",
                                "potion",
                                "signal",
                                "biome",
                                "harm")
                        .contains(source(tree, r))
                || "nameColor".equals(r.key())
                || "color".equals(r.key())
                || GrowPieces.mine(r)
                || r.value().isJsonPrimitive() && r.value().getAsJsonPrimitive().isNumber();
    }

    /** With the names the author reads. */
    static List<Option> colors() {
        return COLORS.stream().map(o -> new Option(o.value(), EditorText.value(o.label()))).toList();
    }

    private static final List<Option> COLORS = List.of(
            new Option("#ffffff", "white"),
            new Option("#ffd479", "gold"),
            new Option("#ff9a6b", "orange"),
            new Option("#ff7b7b", "red"),
            new Option("#ff9fd6", "pink"),
            new Option("#c79bff", "purple"),
            new Option("#7ec8ff", "blue"),
            new Option("#7fe8d8", "aqua"),
            new Option("#9be27a", "green"),
            new Option("#b8bcc8", "gray"));

    /** A document another one points to. */
    record Link(String kind, String id) {}

    /** The document a line points to (for a variable, the variables file of its story), or null. */
    static Link link(DocTree tree, DocTree.Row r) {
        if (!r.value().isJsonPrimitive() || !r.value().getAsJsonPrimitive().isString()) return null;
        String source = source(tree, r);
        String id = r.value().getAsString();
        if (!DOCUMENTS.contains(source) || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) return null;
        if (source.equals("hero")) return new Link("npc", id);
        return source.equals("variable")
                ? new Link("variables", id.substring(0, id.indexOf(':')) + ":variables")
                : new Link(source, id);
    }

    static JsonObject owner(DocTree.Row r) {
        return r.parent().isJsonObject() ? r.parent().getAsJsonObject() : new JsonObject();
    }

    static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    static boolean comic(DocTree.Row r) {
        return text(owner(r), "type").equals("comic");
    }

    /** Whether the line belongs to how large words are shown. */
    static boolean look(DocTree.Row r) {
        return r.path().matches(".*look\\.[a-z]+");
    }

    /** What an id in a line names: "npc", "item", ..., or "" when it is no id. */
    static String source(DocTree tree, DocTree.Row r) {
        String folk = FolkPieces.source(tree, r);
        if (!folk.isEmpty()) return folk;
        if (r.key() == null)
            return r.path().startsWith("participants[")
                    ? "npc"
                    : r.path().matches(".*wears\\[\\d+]")
                            ? "item"
                    : r.path().matches(".*only\\[\\d+]")
                            ? roles(tree, r.path()) ? "role" : "realm"
                    : r.path().matches(".*forget\\[\\d+]")
                            ? "variable"
                            : r.path().matches(".*offer\\[\\d+]")
                                    ? "hero"
                                    : r.path().matches(".*(blocks|plants)\\[\\d+]")
                                            ? "block"
                                            : r.path().matches(".*poses\\[\\d+]") ? "animation" : "";
        JsonObject owner = owner(r);
        boolean root = owner == tree.doc;
        return switch (r.key()) {
            case "speaker", "npc", "giver", "guest" -> "npc";
            case "dialogue", "talk" -> "dialogue";
            case "quest", "note", "realm", "panel", "chapter", "ending", "hero", "scene", "skin", "particle", "effect", "potion" ->
                r.key();
            case "style" -> comic(r) ? "" : "style";
            case "as" -> look(r) ? "" : "hero";
            case "var", "set", "into" -> "variable";
            case "item" ->
                text(owner, "kind").matches("collect|give")
                                || text(owner, "fn").matches("holds|wears|lies|chest_has")
                                || r.path().matches(".*(sizes|wants|reacts)\\[.*")
                        ? "item_or_tag"
                        : "item";
            case "icon", "pay", "fuel", "mainhand", "offhand" -> "item";
            case "anim", "idle", "gait", "doing", "near", "taken", "move" -> "animation";
            case "walk", "run" -> root || r.path().startsWith("moves.") ? "animation" : "";
            case "sneak", "air", "climb", "water" -> r.path().startsWith("moves.") ? "animation" : "";
            case "model" -> text(owner, "kind").equals("geckolib") ? "model3d" : "";
            case "wall", "letters" -> look(r) ? "block" : "";
            case "block", "only", "material", "walls" -> "block";
            case "from", "to" -> r.path().contains("rounds[") ? "block" : "";
            case "frame", "room" -> !text(owner, "type").equals("glass") ? "" : r.key().equals("room") ? "anchor" : "block";
            case "by" -> FarPieces.by(r.path(), text(owner, "type")).isEmpty() ? "harm" : "";
            case "picture" -> tree.kind.equals("effect") ? "picture" : "shot";
            case "mover" -> text(owner, "type").equals("effort") ? "mover" : "";
            case "look" -> text(owner, "type").matches("gun|effort|tape") ? "machine" : "";
            case "missing" -> "item";
            case "things" -> text(owner, "type").equals("haunt") ? "item" : "";
            case "use" -> r.value().isJsonPrimitive() && owner.has("missing") ? "item" : "";
            case "entity", "carrier" -> "entity";
            case "of" -> TriggerPieces.of(owner);
            case "name" -> text(owner, "type").equals("signal") ? "signal" : text(owner, "type").equals("mover") && !owner.has("from") ? "mover" : owner.has("off") && text(owner, "type").matches("weightless|ray|dome|gun|effort|haunt|tape|dolls|loose") ? text(owner, "type") : text(owner, "type").equals("shove") ? "loose" : "";
            case "is" -> text(owner, "fn").matches("biome|dimension|mod|advancement") ? text(owner, "fn") : "";
            case "event" -> owner.has("fn") ? "trigger" : "";
            case "answer" -> owner.has("fn") ? "answer" : "";
            case "sound", "voice", "music" -> "sound";
            case "anchor", "other" -> "anchor";
            case "role" -> owner.has("npc") || owner.has("name") ? "" : "role";
            case "at" -> text(owner, "type").equals("roles") ? "role" : "";
            case "with" -> tree.kind.equals("role") ? "npc" : "";
            case "spawn" -> tree.kind.matches("realm|project") ? "anchor" : "";
            case "build" -> "build";
            case "inside" -> text(owner, "type").equals("rift") ? "block" : "";
            case "entry", "else", "timeoutNext" -> "node";
            case "next" -> root ? tree.kind : "node";
            case "id" ->
                switch (text(owner, "fn")) {
                    case "flag", "var" -> "variable";
                    case "quest_state" -> "quest";
                    case "reached" -> "reached";
                    default -> "";
                };
            default -> "";
        };
    }

    /** A list of characters, not of worlds. */
    static boolean roles(DocTree tree, String only) {
        return Form.row(tree, only.replaceAll("\\.?only(\\[\\d+])?$", "")) instanceof DocTree.Row a
                && a.value() instanceof JsonObject o
                && text(o, "type").equals("roles");
    }

    /** Whether this "kind" is a value of the author and not what the part is. */
    static boolean chosen(DocTree tree, DocTree.Row r) {
        return !Closed.of(tree, r).isEmpty() || GrowPieces.mine(r);
    }

    /** Who a track moves, or what a camera, an actor or a quest mark points at. */
    private static List<Option> targets(DocTree tree, DocTree.Row r, Known known) {
        List<Option> out = new ArrayList<>();
        boolean track = r.path().matches("tracks\\[\\d+]\\.target");
        boolean scene = tree.kind.equals("scene");
        if (scene && (!track || text(owner(r), "type").matches("anim|actor|pose"))) out.add(new Option("player", ""));
        if (tree.doc.has("actors")) {
            for (JsonElement e : tree.doc.getAsJsonArray("actors")) {
                JsonObject a = e.getAsJsonObject();
                out.add(new Option((track ? "" : "actor:") + text(a, "id"), text(a, "npc")));
            }
        }
        if (tree.kind.equals("dialogue")) {
            out.add(new Option("player", ""));
            for (Option o : NodePieces.spawned(tree)) out.add(new Option("actor:" + o.value(), o.label()));
        }
        if (scene && !track) for (Option o : ids(tree, "props")) out.add(new Option("actor:" + o.value(), o.label()));
        if (!track) for (Option a : known.of("anchor")) out.add(new Option("anchor:" + a.value(), ""));
        return out;
    }

    static List<Option> checkpoints(DocTree tree) {
        List<Option> out = new ArrayList<>();
        for (int t = 0; t < SceneKeys.tracks(tree.doc).size(); t++) {
            for (JsonElement e : SceneKeys.keys(tree.doc, t)) {
                JsonObject k = e.getAsJsonObject();
                if (text(k, "action").equals("checkpoint"))
                    out.add(new Option(text(k, "name"), SceneKeys.number(k, "t") / 20f + "s"));
            }
        }
        return out;
    }

    /** Everybody in a scene, the player too. */
    static List<Option> bodies(DocTree tree) {
        return Stream.concat(Stream.of(new Option("player", "")), ids(tree, "actors").stream()).collect(Collectors.toList());
    }

    /** The actors or the things of a scene. */
    private static List<Option> ids(DocTree tree, String list) {
        List<Option> out = new ArrayList<>();
        if (!tree.doc.has(list)) return out;
        for (JsonElement e : tree.doc.getAsJsonArray(list)) {
            JsonObject a = e.getAsJsonObject();
            String what = a.has("npc") ? Script.who(tree, text(a, "id")) : "";
            for (String k : new String[] {"item", "block", "entity"}) if (a.has(k)) what = text(a, k);
            out.add(new Option(text(a, "id"), what));
        }
        return out;
    }
}
