package dev.mce.data.codec;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Union chosen by which key is present, e.g. rewards {@code {"item": ...}} vs {@code {"xp": 50}},
 * or project start refs {@code {"scene": id}}. Exactly one marker key must be present.
 */
public final class UnionCodec {
    private UnionCodec() {}

    public static <A> Builder<A> builder() {
        return new Builder<>();
    }

    private record Variant<A, V extends A>(String marker, Class<V> type, MapCodec<V> codec) {}

    public static final class Builder<A> {
        private final List<Variant<A, ? extends A>> variants = new ArrayList<>();

        public <V extends A> Builder<A> add(String marker, Class<V> type, MapCodec<V> codec) {
            variants.add(new Variant<>(marker, type, codec));
            return this;
        }

        public Codec<A> build() {
            List<Variant<A, ? extends A>> copy = List.copyOf(variants);
            String markers = copy.stream().map(Variant::marker).collect(Collectors.joining(", "));
            return new Codec<>() {
                @Override
                public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
                    DataResult<MapLike<T>> map =
                            ops.getMap(input).mapError(m -> ErrorPaths.line("", "expected an object"));
                    return map.flatMap(m -> decodeMap(ops, m)).map(a -> Pair.of(a, input));
                }

                private <T> DataResult<A> decodeMap(DynamicOps<T> ops, MapLike<T> map) {
                    List<Variant<A, ? extends A>> present = copy.stream()
                            .filter(v -> map.get(v.marker()) != null)
                            .toList();
                    if (present.size() != 1) {
                        return DataResult.error(() -> ErrorPaths.line("", "expected exactly one of: " + markers));
                    }
                    return decodeVariant(ops, map, present.get(0));
                }

                @SuppressWarnings("unchecked")
                private <T, V extends A> DataResult<A> decodeVariant(
                        DynamicOps<T> ops, MapLike<T> map, Variant<A, V> v) {
                    return StrictCodec.decodeMap(ops, map, StrictCodec.allowed(ops, v.codec()), v.codec())
                            .map(x -> (A) x);
                }

                @Override
                public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
                    for (Variant<A, ? extends A> v : copy) {
                        if (v.type().isInstance(input)) return encodeVariant(v, input, ops, prefix);
                    }
                    return DataResult.error(() -> "no union variant for " + input);
                }

                private <T, V extends A> DataResult<T> encodeVariant(
                        Variant<A, V> v, A input, DynamicOps<T> ops, T prefix) {
                    return v.codec()
                            .encode(v.type().cast(input), ops, ops.mapBuilder())
                            .build(prefix);
                }
            };
        }
    }
}
