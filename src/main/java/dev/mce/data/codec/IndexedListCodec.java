package dev.mce.data.codec;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.ListBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** List codec that reports every bad element with its index ("[3]...") and enforces size bounds. */
public final class IndexedListCodec {
    private IndexedListCodec() {}

    public static <A> Codec<List<A>> of(Codec<A> element) {
        return of(element, 0, Integer.MAX_VALUE);
    }

    public static <A> Codec<List<A>> of(Codec<A> element, int min, int max) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<List<A>, T>> decode(DynamicOps<T> ops, T input) {
                DataResult<java.util.stream.Stream<T>> stream = ops.getStream(input);
                if (stream.isError()) return DataResult.error(() -> ErrorPaths.line("", "expected a list"));
                List<T> items = stream.getOrThrow().collect(Collectors.toList());
                List<A> out = new ArrayList<>(items.size());
                List<String> errors = new ArrayList<>();
                for (int i = 0; i < items.size(); i++) {
                    String seg = "[" + i + "]";
                    DataResult<A> r = element.parse(ops, items.get(i));
                    r.error().ifPresent(e -> errors.add(ErrorPaths.prefix(seg, e.message())));
                    r.result().ifPresent(out::add);
                }
                if (items.size() < min || items.size() > max) {
                    errors.add(ErrorPaths.line("", "expected " + min + ".." + max + " entries, got " + items.size()));
                }
                if (!errors.isEmpty()) {
                    String msg = String.join("; ", errors);
                    return DataResult.error(() -> msg);
                }
                return DataResult.success(Pair.of(ImmutableList.copyOf(out), input));
            }

            @Override
            public <T> DataResult<T> encode(List<A> input, DynamicOps<T> ops, T prefix) {
                ListBuilder<T> builder = ops.listBuilder();
                for (A a : input) builder.add(element.encodeStart(ops, a));
                return builder.build(prefix);
            }
        };
    }
}
