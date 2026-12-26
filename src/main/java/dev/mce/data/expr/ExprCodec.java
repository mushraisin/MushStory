package dev.mce.data.expr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import dev.mce.data.codec.ErrorPaths;
import dev.mce.data.model.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * JSON form of {@link Expr}. Expressions mix primitives and several object shapes, which DFU
 * dispatch cannot express cleanly, so this codec converts to Gson and parses by hand. Encoding is
 * canonical: {@code {op, args:[{var}, literal]}} comparisons are written in the shorthand form.
 */
public final class ExprCodec {
    private ExprCodec() {}

    public static final Codec<Expr> CODEC = Codec.PASSTHROUGH.comapFlatMap(
            d -> parse(d.convert(JsonOps.INSTANCE).getValue(), ""), e -> new Dynamic<>(JsonOps.INSTANCE, write(e)));

    public static DataResult<Expr> parse(JsonElement json, String path) {
        if (json == null || json.isJsonNull()) return err(path, "expected an expression");
        if (json.isJsonPrimitive())
            return Value.fromJson(json).map(v -> (Expr) new Expr.Literal(v)).mapError(m -> ErrorPaths.prefix(path, m));
        if (json.isJsonArray()) return err(path, "a list is not an expression (use all/any)");
        JsonObject o = json.getAsJsonObject();
        if (o.has("all")) return parseList(o, "all", path).map(Expr.All::new);
        if (o.has("any")) return parseList(o, "any", path).map(Expr.Any::new);
        if (o.has("not"))
            return only(o, path, "not")
                    .flatMap(x -> parse(o.get("not"), join(path, "not")))
                    .map(Expr.Not::new);
        if (o.has("fn")) return FunctionParser.parse(o, path);
        if (o.has("var") && o.has("op")) return parseShorthand(o, path);
        if (o.has("var"))
            return only(o, path, "var").flatMap(x -> id(o, "var", path)).map(Expr.Var::new);
        if (o.has("op")) return parseOp(o, path);
        return err(path, "unknown expression; expected all, any, not, fn, var or op");
    }

    private static DataResult<List<Expr>> parseList(JsonObject o, String key, String path) {
        DataResult<String> keys = only(o, path, key);
        if (keys.isError()) return keys.map(x -> List.of());
        if (!o.get(key).isJsonArray()) return err(join(path, key), "expected a list");
        return parseArgs(o.getAsJsonArray(key), join(path, key));
    }

    static DataResult<List<Expr>> parseArgs(JsonArray arr, String path) {
        List<Expr> out = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < arr.size(); i++) {
            DataResult<Expr> r = parse(arr.get(i), path + "[" + i + "]");
            r.result().ifPresent(out::add);
            r.error().ifPresent(e -> errors.add(e.message()));
        }
        if (!errors.isEmpty()) {
            String msg = String.join("; ", errors);
            return DataResult.error(() -> msg);
        }
        return DataResult.success(out);
    }

    private static DataResult<Expr> parseOp(JsonObject o, String path) {
        DataResult<String> keys = only(o, path, "op", "args");
        if (keys.isError()) return keys.map(x -> null);
        DataResult<Operator> op = operator(o, path);
        if (op.isError()) return op.map(x -> null);
        Operator operator = op.getOrThrow();
        if (!o.has("args") || !o.get("args").isJsonArray()) return err(join(path, "args"), "expected a list");
        JsonArray args = o.getAsJsonArray("args");
        if (args.size() < operator.minArgs || args.size() > operator.maxArgs) {
            return err(
                    join(path, "args"),
                    "operator " + operator.symbol + " takes "
                            + (operator.minArgs == operator.maxArgs ? operator.minArgs : operator.minArgs + "+")
                            + " arguments, got " + args.size());
        }
        return parseArgs(args, join(path, "args")).map(a -> new Expr.Op(operator, a));
    }

    private static DataResult<Expr> parseShorthand(JsonObject o, String path) {
        DataResult<String> keys = only(o, path, "var", "op", "value");
        if (keys.isError()) return keys.map(x -> null);
        DataResult<Operator> op = operator(o, path);
        if (op.isError()) return op.map(x -> null);
        Operator operator = op.getOrThrow();
        if (operator.kind != Operator.Kind.COMPARE && operator.kind != Operator.Kind.EQUALITY) {
            return err(join(path, "op"), "shorthand form supports only comparisons");
        }
        if (!o.has("value")) return err(join(path, "value"), "missing required field");
        return id(o, "var", path)
                .flatMap(id -> parse(o.get("value"), join(path, "value")).map(v ->
                        (Expr) new Expr.Op(operator, List.of(new Expr.Var(id), v))));
    }

    private static DataResult<Operator> operator(JsonObject o, String path) {
        JsonElement e = o.get("op");
        if (!(e instanceof JsonPrimitive p) || !p.isString())
            return err(join(path, "op"), "expected an operator string");
        String s = p.getAsString();
        return Operator.bySymbol(s)
                .map(DataResult::success)
                .orElseGet(() -> err(join(path, "op"), "unknown operator '" + s + "'"));
    }

    static DataResult<ResourceLocation> id(JsonObject o, String key, String path) {
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isString()) {
            ResourceLocation id = ResourceLocation.tryParse(p.getAsString());
            if (id != null && p.getAsString().indexOf(':') > 0) return DataResult.success(id);
        }
        return err(join(path, key), "expected an id namespace:path");
    }

    /** Rejects keys other than {@code allowed} (strictness, DATA_FORMAT §1). */
    static DataResult<String> only(JsonObject o, String path, String... allowed) {
        Set<String> ok = Set.of(allowed);
        List<String> unknown =
                o.keySet().stream().filter(k -> !ok.contains(k)).sorted().toList();
        if (unknown.isEmpty()) return DataResult.success("");
        String msg = String.join(
                "; ",
                unknown.stream()
                        .map(k -> ErrorPaths.line(join(path, k), "unknown field"))
                        .toList());
        return DataResult.error(() -> msg);
    }

    static String join(String path, String seg) {
        return path.isEmpty() ? seg : path + "." + seg;
    }

    static <R> DataResult<R> err(String path, String message) {
        return DataResult.error(() -> ErrorPaths.line(path, message));
    }

    public static JsonElement write(Expr e) {
        return switch (e) {
            case Expr.Literal l -> Value.toJson(l.value());
            case Expr.Var v -> obj("var", new JsonPrimitive(v.id().toString()));
            case Expr.All a -> obj("all", array(a.args()));
            case Expr.Any a -> obj("any", array(a.args()));
            case Expr.Not n -> obj("not", write(n.arg()));
            case Expr.Op op -> writeOp(op);
            case Expr.Fn fn -> FunctionParser.write(fn);
        };
    }

    private static JsonElement writeOp(Expr.Op op) {
        boolean comparison = op.op().kind == Operator.Kind.COMPARE || op.op().kind == Operator.Kind.EQUALITY;
        if (comparison && op.args().get(0) instanceof Expr.Var v && op.args().get(1) instanceof Expr.Literal lit) {
            JsonObject o = new JsonObject();
            o.addProperty("var", v.id().toString());
            o.addProperty("op", op.op().symbol);
            o.add("value", Value.toJson(lit.value()));
            return o;
        }
        JsonObject o = new JsonObject();
        o.addProperty("op", op.op().symbol);
        o.add("args", array(op.args()));
        return o;
    }

    private static JsonArray array(List<Expr> list) {
        JsonArray a = new JsonArray();
        list.forEach(x -> a.add(write(x)));
        return a;
    }

    private static JsonObject obj(String key, JsonElement value) {
        JsonObject o = new JsonObject();
        o.add(key, value);
        return o;
    }

    static DataResult<Target> target(JsonElement json, String path) {
        return Target.CODEC.parse(JsonOps.INSTANCE, json).mapError(m -> ErrorPaths.prefix(path, m));
    }
}
