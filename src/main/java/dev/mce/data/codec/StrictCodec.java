package dev.mce.data.codec;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Object codec that rejects unknown fields. DFU silently ignores extra keys, which hides typos
 * like "nxet"; DATA_FORMAT §1 makes them load errors instead.
 */
public final class StrictCodec {
    private StrictCodec() {}

    public static <A> Codec<A> of(MapCodec<A> map) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getMap(input)
                        .mapError(m -> ErrorPaths.line("", "expected an object"))
                        .flatMap(mapLike -> decodeMap(ops, mapLike, allowed(ops, map), map))
                        .map(a -> Pair.of(a, input));
            }

            @Override
            public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
                return map.encoder().encode(input, ops, prefix);
            }

            @Override
            public String toString() {
                return "Strict[" + map + "]";
            }
        };
    }

    static <T> Set<String> allowed(DynamicOps<T> ops, MapCodec<?> map) {
        return map.keys(ops).map(k -> ops.getStringValue(k).result().orElse("")).collect(Collectors.toSet());
    }

    /** Decodes {@code input} with {@code map} after checking keys against {@code allowed}. */
    static <A, T> DataResult<A> decodeMap(DynamicOps<T> ops, MapLike<T> input, Set<String> allowed, MapCodec<A> map) {
        List<String> unknown = new ArrayList<>();
        input.entries().forEach(e -> {
            String key = ops.getStringValue(e.getFirst()).result().orElse("?");
            if (!allowed.contains(key)) unknown.add(key);
        });
        DataResult<A> decoded = map.decode(ops, input);
        if (unknown.isEmpty()) return decoded;
        String known = String.join(" ", new TreeSet<>(allowed));
        String unknownMsg = unknown.stream()
                .sorted()
                .map(k -> ErrorPaths.line(k, "unknown field, known here: " + known))
                .collect(Collectors.joining("; "));
        return decoded.isError() ? decoded.mapError(m -> unknownMsg + "; " + m) : DataResult.error(() -> unknownMsg);
    }
}
