package dev.mce.data.expr;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Target;
import dev.mce.data.model.Together;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Parses and writes the {@code {"fn": ...}} whitelist (DATA_FORMAT §5.2). An unknown function
 * name is a load error, never a runtime surprise.
 */
final class FunctionParser {
    private FunctionParser() {}

    static DataResult<Expr> parse(JsonObject o, String path) {
        JsonElement fnEl = o.get("fn");
        if (!(fnEl instanceof JsonPrimitive p) || !p.isString())
            return ExprCodec.err(ExprCodec.join(path, "fn"), "expected a function name");
        String fn = p.getAsString();
        return switch (fn) {
            case "has_item" ->
                ExprCodec.only(o, path, "fn", "item", "count", "tag")
                        .flatMap(x -> ExprCodec.id(o, "item", path))
                        .flatMap(item -> intArg(o, "count", 1, path)
                                .flatMap(count -> boolArg(o, "tag", false, path)
                                        .map(tag -> (Expr) new Expr.HasItem(item, count, tag))));
            case "flag" ->
                ExprCodec.only(o, path, "fn", "id")
                        .flatMap(x -> ExprCodec.id(o, "id", path))
                        .map(Expr.Flag::new);
            case "var" ->
                ExprCodec.only(o, path, "fn", "id")
                        .flatMap(x -> ExprCodec.id(o, "id", path))
                        .map(Expr.Var::new);
            case "quest_state" ->
                ExprCodec.only(o, path, "fn", "id")
                        .flatMap(x -> ExprCodec.id(o, "id", path))
                        .map(Expr.QuestState::new);
            case "objective_done" ->
                ExprCodec.only(o, path, "fn", "quest", "objective")
                        .flatMap(x -> ExprCodec.id(o, "quest", path))
                        .flatMap(
                                q -> stringArg(o, "objective", path).map(obj -> (Expr) new Expr.ObjectiveDone(q, obj)));
            case "distance_to" ->
                ExprCodec.only(o, path, "fn", "target")
                        .flatMap(x -> o.has("target")
                                ? ExprCodec.target(o.get("target"), ExprCodec.join(path, "target"))
                                : ExprCodec.<Target>err(ExprCodec.join(path, "target"), "missing required field"))
                        .map(Expr.DistanceTo::new);
            case "player_count" ->
                ExprCodec.only(o, path, "fn", "range")
                        .flatMap(x -> doubleArg(o, "range", -1, path))
                        .map(Expr.PlayerCount::new);
            case "knows" ->
                ExprCodec.only(o, path, "fn", "npc")
                        .flatMap(x -> ExprCodec.id(o, "npc", path))
                        .map(Expr.Knows::new);
            case "has_note" ->
                ExprCodec.only(o, path, "fn", "note")
                        .flatMap(x -> ExprCodec.id(o, "note", path))
                        .map(Expr.HasNote::new);
            case "hour" ->
                ExprCodec.only(o, path, "fn", "from", "to")
                        .flatMap(x -> doubleArg(o, "from", 0, path))
                        .flatMap(from -> doubleArg(o, "to", 24, path).map(to -> new Expr.Hours(from, to)));
            case "plays" ->
                ExprCodec.only(o, path, "fn", "hero")
                        .flatMap(x -> o.has("hero") && o.get("hero").isJsonPrimitive()
                                ? com.mojang.serialization.DataResult.success(
                                        o.get("hero").getAsString())
                                : ExprCodec.<String>err(ExprCodec.join(path, "hero"), "missing required field"))
                        .map(Expr.Plays::new);
            case String level
            when Expr.Level.PLAIN.contains(level) ->
                ExprCodec.only(o, path, "fn").map(x -> new Expr.Level(level, ""));
            case "role_step" ->
                ExprCodec.only(o, path, "fn", "role", "step")
                        .flatMap(x -> ExprCodec.id(o, "role", path))
                        .flatMap(id -> stringArg(o, "step", path).map(step -> new Expr.Level("role_step", id + "/" + step)));
            case String level
            when Expr.Level.ABOUT.containsKey(level) -> {
                String about = Expr.Level.ABOUT.get(level);
                yield ExprCodec.only(o, path, "fn", about)
                        .flatMap(x -> about.equals("board") // the name of a list of points is no id
                                ? stringArg(o, about, path)
                                : ExprCodec.id(o, about, path).map(Object::toString))
                        .map(what -> new Expr.Level(level, what));
            }
            case String now
            when Expr.Now.KEYS.containsKey(now) -> now(o, now, path);
            case String who
            when Expr.Who.KEYS.containsKey(who) -> who(o, who, path);
            case String at
            when Expr.There.KEYS.containsKey(at) -> there(o, at, path);
            case "growth" ->
                ExprCodec.only(o, path, "fn", "id", "kind")
                        .flatMap(x -> o.has("id") && o.get("id").isJsonPrimitive()
                                ? com.mojang.serialization.DataResult.success(
                                        o.get("id").getAsString())
                                : ExprCodec.<String>err(ExprCodec.join(path, "id"), "missing required field"))
                        .map(id -> new Expr.Level(
                                "growth",
                                o.has("kind") ? id + "/" + o.get("kind").getAsString() : id));
            case "wounds" ->
                ExprCodec.only(o, path, "fn", "part")
                        .map(x -> new Expr.Level(
                                "wounds", o.has("part") ? o.get("part").getAsString() : ""));
            case "looped" ->
                ExprCodec.only(o, path, "fn", "times")
                        .flatMap(x -> doubleArg(o, "times", 1, path))
                        .map(n -> new Expr.Looped(n.intValue()));
            case "has_clue" ->
                ExprCodec.only(o, path, "fn", "clue")
                        .flatMap(x -> o.has("clue") && o.get("clue").isJsonPrimitive()
                                ? com.mojang.serialization.DataResult.success(
                                        o.get("clue").getAsString())
                                : ExprCodec.<String>err(ExprCodec.join(path, "clue"), "missing required field"))
                        .map(Expr.HasClue::new);
            case "reached" ->
                ExprCodec.only(o, path, "fn", "id")
                        .flatMap(x -> ExprCodec.id(o, "id", path))
                        .map(Expr.Reached::new);
            case "seen" ->
                ExprCodec.only(o, path, "fn", "npc")
                        .flatMap(x -> someone(o, path))
                        .map(Expr.Seen::new);
            case "together" ->
                ExprCodec.only(o, path, "fn", "npc", "how")
                        .flatMap(x -> someone(o, path))
                        .flatMap(npc -> how(o, path).map(how -> (Expr) new Expr.With(npc, how)));
            default -> ExprCodec.err(ExprCodec.join(path, "fn"), "unknown function '" + fn + "'");
        };
    }

    static JsonElement write(Expr.Fn fn) {
        JsonObject o = new JsonObject();
        switch (fn) {
            case Expr.HasItem h -> {
                o.addProperty("fn", "has_item");
                o.addProperty("item", h.item().toString());
                if (h.count() != 1) o.addProperty("count", h.count());
                if (h.tag()) o.addProperty("tag", true);
            }
            case Expr.Flag f -> {
                o.addProperty("fn", "flag");
                o.addProperty("id", f.id().toString());
            }
            case Expr.QuestState q -> {
                o.addProperty("fn", "quest_state");
                o.addProperty("id", q.quest().toString());
            }
            case Expr.ObjectiveDone d -> {
                o.addProperty("fn", "objective_done");
                o.addProperty("quest", d.quest().toString());
                o.addProperty("objective", d.objective());
            }
            case Expr.DistanceTo d -> {
                o.addProperty("fn", "distance_to");
                o.add(
                        "target",
                        Target.CODEC.encodeStart(JsonOps.INSTANCE, d.target()).getOrThrow());
            }
            case Expr.PlayerCount c -> {
                o.addProperty("fn", "player_count");
                if (c.range() != -1) o.addProperty("range", c.range());
            }
            case Expr.Seen s -> {
                o.addProperty("fn", "seen");
                s.npc().ifPresent(n -> o.addProperty("npc", n.toString()));
            }
            case Expr.With w -> {
                o.addProperty("fn", "together");
                w.npc().ifPresent(n -> o.addProperty("npc", n.toString()));
                w.how().ifPresent(h -> o.addProperty("how", h.id));
            }
            case Expr.Reached r -> {
                o.addProperty("fn", "reached");
                o.addProperty("id", r.id().toString());
            }
            case Expr.Hours h -> {
                o.addProperty("fn", "hour");
                o.addProperty("from", h.from());
                o.addProperty("to", h.to());
            }
            case Expr.Plays h -> {
                o.addProperty("fn", "plays");
                o.addProperty("hero", h.hero());
            }
            case Expr.Looped l -> {
                o.addProperty("fn", "looped");
                o.addProperty("times", l.times());
            }
            case Expr.Level l -> {
                o.addProperty("fn", l.of());
                if (l.of().equals("growth")) {
                    String[] part = l.what().split("/", 2);
                    o.addProperty("id", part[0]);
                    if (part.length > 1) o.addProperty("kind", part[1]);
                } else if (l.of().equals("role_step")) {
                    int at = l.what().lastIndexOf('/');
                    o.addProperty("role", l.what().substring(0, at));
                    o.addProperty("step", l.what().substring(at + 1));
                } else if (!l.what().isEmpty())
                    o.addProperty(Expr.Level.ABOUT.getOrDefault(l.of(), "part"), l.what());
            }
            case Expr.Now n -> {
                o.addProperty("fn", n.of());
                o.addProperty(Expr.Now.KEYS.get(n.of()), n.what());
            }
            case Expr.Who w -> {
                o.addProperty("fn", w.of());
                o.addProperty("npc", w.npc().toString());
                o.addProperty(Expr.Who.KEYS.get(w.of()), w.what());
            }
            case Expr.There t -> {
                o.addProperty("fn", t.of());
                t.anchor().ifPresent(a -> o.addProperty("anchor", a));
                if (!t.pos().equals(V3.ZERO))
                    o.add("pos", V3.CODEC.encodeStart(JsonOps.INSTANCE, t.pos()).getOrThrow());
                String what = Expr.There.KEYS.get(t.of());
                if (!what.isEmpty()) o.addProperty(what, t.what());
                if (t.counts() && t.count() != 1) o.addProperty("count", t.count());
                if (t.ranges() && t.range() != RANGE) o.addProperty("range", t.range());
            }
            case Expr.HasClue c -> {
                o.addProperty("fn", "has_clue");
                o.addProperty("clue", c.clue());
            }
            case Expr.HasNote n -> {
                o.addProperty("fn", "has_note");
                o.addProperty("note", n.note().toString());
            }
            case Expr.Knows k -> {
                o.addProperty("fn", "knows");
                o.addProperty("npc", k.npc().toString());
            }
        }
        return o;
    }

    /** How far around a place something still is there. */
    private static final double RANGE = 3;

    private static DataResult<Expr> now(JsonObject o, String of, String path) {
        String key = Expr.Now.KEYS.get(of), words = Expr.Now.WORDS.get(of);
        return ExprCodec.only(o, path, "fn", key)
                .flatMap(x -> stringArg(o, key, path))
                .flatMap(what -> words == null || List.of(words.split(" ")).contains(what)
                        ? DataResult.success((Expr) new Expr.Now(of, what))
                        : ExprCodec.err(ExprCodec.join(path, key), "expected one of: " + words));
    }

    private static DataResult<Expr> who(JsonObject o, String of, String path) {
        String key = Expr.Who.KEYS.get(of);
        boolean closed = key.equals("is");
        return ExprCodec.only(o, path, "fn", "npc", key)
                .flatMap(x -> ExprCodec.id(o, "npc", path))
                .flatMap(npc -> stringArg(o, key, path)
                        .flatMap(what -> !closed || List.of(Expr.Who.WORDS.split(" ")).contains(what)
                                ? DataResult.success((Expr) new Expr.Who(of, npc, what))
                                : ExprCodec.err(ExprCodec.join(path, key), "expected one of: " + Expr.Who.WORDS)));
    }

    private static DataResult<Expr> there(JsonObject o, String of, String path) {
        String key = Expr.There.KEYS.get(of);
        Expr.There kind = new Expr.There(of, Optional.empty(), V3.ZERO, "", 1, RANGE);
        List<String> may = new ArrayList<>(List.of("fn", "anchor", "pos"));
        if (!key.isEmpty()) may.add(key);
        if (kind.counts()) may.add("count");
        if (kind.ranges()) may.add("range");
        return ExprCodec.only(o, path, may.toArray(String[]::new))
                .flatMap(x -> o.has("anchor")
                        ? stringArg(o, "anchor", path).map(Optional::of)
                        : DataResult.success(Optional.<String>empty()))
                .flatMap(anchor -> (o.has("pos")
                                ? V3.CODEC
                                        .parse(JsonOps.INSTANCE, o.get("pos"))
                                        .mapError(e -> ExprCodec.join(path, "pos") + ": " + e)
                                : DataResult.success(V3.ZERO))
                        .flatMap(pos -> (key.isEmpty() ? DataResult.success("") : stringArg(o, key, path))
                                .flatMap(what -> intArg(o, "count", 1, path)
                                        .flatMap(count -> doubleArg(o, "range", RANGE, path)
                                                .map(range -> (Expr)
                                                        new Expr.There(of, anchor, pos, what, count, range))))));
    }

    private static DataResult<Optional<ResourceLocation>> someone(JsonObject o, String path) {
        return o.has("npc") ? ExprCodec.id(o, "npc", path).map(Optional::of) : DataResult.success(Optional.empty());
    }

    private static DataResult<Optional<Together>> how(JsonObject o, String path) {
        if (!o.has("how")) return DataResult.success(Optional.empty());
        return Together.CODEC
                .parse(JsonOps.INSTANCE, o.get("how"))
                .map(Optional::of)
                .mapError(e -> ExprCodec.join(path, "how") + ": " + e);
    }

    private static DataResult<Integer> intArg(JsonObject o, String key, int def, String path) {
        if (!o.has(key)) return DataResult.success(def);
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isNumber() && p.getAsString().matches("-?\\d+")) {
            int v = p.getAsInt();
            if (v >= 1) return DataResult.success(v);
        }
        return ExprCodec.err(ExprCodec.join(path, key), "expected a positive integer");
    }

    private static DataResult<Double> doubleArg(JsonObject o, String key, double def, String path) {
        if (!o.has(key)) return DataResult.success(def);
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isNumber()) return DataResult.success(p.getAsDouble());
        return ExprCodec.err(ExprCodec.join(path, key), "expected a number");
    }

    private static DataResult<Boolean> boolArg(JsonObject o, String key, boolean def, String path) {
        if (!o.has(key)) return DataResult.success(def);
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isBoolean()) return DataResult.success(p.getAsBoolean());
        return ExprCodec.err(ExprCodec.join(path, key), "expected true or false");
    }

    private static DataResult<String> stringArg(JsonObject o, String key, String path) {
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isString() && !p.getAsString().isBlank())
            return DataResult.success(p.getAsString());
        return ExprCodec.err(ExprCodec.join(path, key), "expected a non-empty string");
    }
}
