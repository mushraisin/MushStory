package dev.mce.data.expr;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.mce.data.codec.ErrorPaths;

/** A typed runtime value: bool, int (64-bit), float (double) or string (also enum values). */
public sealed interface Value {
    Bool TRUE = new Bool(true);
    Bool FALSE = new Bool(false);

    ExprType type();

    record Bool(boolean value) implements Value {
        @Override
        public ExprType type() {
            return ExprType.BOOL;
        }
    }

    record Int(long value) implements Value {
        @Override
        public ExprType type() {
            return ExprType.INT;
        }
    }

    record Flt(double value) implements Value {
        @Override
        public ExprType type() {
            return ExprType.FLOAT;
        }
    }

    record Str(String value) implements Value {
        @Override
        public ExprType type() {
            return ExprType.STRING;
        }
    }

    static Value of(boolean b) {
        return b ? TRUE : FALSE;
    }

    /** Numeric view; only valid for INT and FLOAT (callers type-check first). */
    default double asDouble() {
        return switch (this) {
            case Int i -> i.value();
            case Flt f -> f.value();
            default -> throw new IllegalStateException("not numeric: " + this);
        };
    }

    default boolean asBool() {
        return this instanceof Bool b && b.value();
    }

    /** JSON primitive → Value. A number with '.', 'e' or 'E' is a float, otherwise an int. */
    static DataResult<Value> fromJson(JsonElement json) {
        if (json instanceof JsonPrimitive p) {
            if (p.isBoolean()) return DataResult.success(of(p.getAsBoolean()));
            if (p.isString()) return DataResult.success(new Str(p.getAsString()));
            if (p.isNumber()) {
                String raw = p.getAsString();
                boolean floaty = raw.indexOf('.') >= 0 || raw.indexOf('e') >= 0 || raw.indexOf('E') >= 0;
                try {
                    return DataResult.success(floaty ? new Flt(Double.parseDouble(raw)) : new Int(Long.parseLong(raw)));
                } catch (NumberFormatException e) {
                    return DataResult.error(() -> ErrorPaths.line("", "invalid number '" + raw + "'"));
                }
            }
        }
        return DataResult.error(() -> ErrorPaths.line("", "expected a bool, number or string"));
    }

    static JsonElement toJson(Value v) {
        return switch (v) {
            case Bool b -> new JsonPrimitive(b.value());
            case Int i -> new JsonPrimitive(i.value());
            case Flt f -> new JsonPrimitive(f.value());
            case Str s -> new JsonPrimitive(s.value());
        };
    }

    Codec<Value> CODEC = Codec.PASSTHROUGH.comapFlatMap(
            d -> fromJson(d.convert(JsonOps.INSTANCE).getValue()),
            v -> new com.mojang.serialization.Dynamic<>(JsonOps.INSTANCE, toJson(v)));
}
