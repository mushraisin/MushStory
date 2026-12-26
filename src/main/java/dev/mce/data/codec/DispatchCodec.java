package dev.mce.data.codec;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Flat, strict "type"-dispatch: {@code {"type": "line", "text": ...}}. Variant fields sit next to
 * the discriminator, as in DATA_FORMAT. Unknown discriminators and unknown fields are errors.
 */
public final class DispatchCodec {
    private DispatchCodec() {}

    public static <A> Builder<A> builder(String key, Function<A, String> typeOf) {
        return new Builder<>(key, typeOf);
    }

    public static final class Builder<A> {
        private final String key;
        private final Function<A, String> typeOf;
        private final Map<String, MapCodec<? extends A>> variants = new LinkedHashMap<>();

        private Builder(String key, Function<A, String> typeOf) {
            this.key = key;
            this.typeOf = typeOf;
        }

        public Builder<A> add(String type, MapCodec<? extends A> codec) {
            if (variants.put(type, codec) != null) throw new IllegalArgumentException("duplicate " + type);
            return this;
        }

        public Codec<A> build() {
            return new Impl<>(key, typeOf, Map.copyOf(variants));
        }
    }

    private record Impl<A>(String key, Function<A, String> typeOf, Map<String, MapCodec<? extends A>> variants)
            implements Codec<A> {

        @Override
        public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
            DataResult<MapLike<T>> map = ops.getMap(input).mapError(m -> ErrorPaths.line("", "expected an object"));
            return map.flatMap(m -> decodeMap(ops, m)).map(a -> Pair.of(a, input));
        }

        @SuppressWarnings("unchecked")
        private <T> DataResult<A> decodeMap(DynamicOps<T> ops, MapLike<T> map) {
            T typeValue = map.get(key);
            if (typeValue == null) return DataResult.error(() -> ErrorPaths.line(key, "missing required field"));
            DataResult<String> type = ops.getStringValue(typeValue);
            if (type.isError()) return DataResult.error(() -> ErrorPaths.line(key, "expected a string"));
            String name = type.getOrThrow();
            MapCodec<? extends A> variant = variants.get(name);
            if (variant == null) {
                return DataResult.error(() -> ErrorPaths.line(
                        key,
                        "unknown " + key + " '" + name + "', known: "
                                + String.join(" ", new TreeSet<>(variants.keySet()))));
            }
            Set<String> allowed = new HashSet<>(StrictCodec.allowed(ops, variant));
            allowed.add(key);
            return StrictCodec.decodeMap(ops, map, allowed, variant).map(a -> (A) a);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
            String name = typeOf.apply(input);
            MapCodec<A> variant = (MapCodec<A>) variants.get(name);
            if (variant == null) return DataResult.error(() -> "no codec for " + key + " " + name);
            RecordBuilder<T> builder = ops.mapBuilder();
            builder.add(key, ops.createString(name));
            return variant.encode(input, ops, builder).build(prefix);
        }
    }
}
