package dev.mce.data.codec;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Field codecs with path-aware errors. Optional fields with a default are omitted on encode
 * when equal to the default, so exported files stay minimal and golden round-trips are exact.
 */
public final class Fields {
    private Fields() {}

    /** Wraps a codec so decode errors are prefixed with {@code segment}. */
    public static <A> Codec<A> at(String segment, Codec<A> codec) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
                return codec.decode(ops, input).mapError(m -> ErrorPaths.prefix(segment, m));
            }

            @Override
            public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
                return codec.encode(input, ops, prefix);
            }

            @Override
            public String toString() {
                return codec.toString();
            }
        };
    }

    public static <A> MapCodec<A> req(String name, Codec<A> codec) {
        return new Field<>(name, codec, null, true);
    }

    public static <A> MapCodec<A> opt(String name, Codec<A> codec, A defaultValue) {
        return new Field<>(name, codec, Objects.requireNonNull(defaultValue, "default"), false);
    }

    public static <A> MapCodec<Optional<A>> opt(String name, Codec<A> codec) {
        return new Field<>(name, codec.xmap(Optional::of, o -> o.orElseThrow()), Optional.empty(), false);
    }

    private static final class Field<A> extends MapCodec<A> {
        private final String name;
        private final Codec<A> codec;
        private final A defaultValue;
        private final boolean required;

        Field(String name, Codec<A> codec, A defaultValue, boolean required) {
            this.name = name;
            this.codec = at(name, codec);
            this.defaultValue = defaultValue;
            this.required = required;
        }

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.of(ops.createString(name));
        }

        @Override
        public <T> DataResult<A> decode(DynamicOps<T> ops, MapLike<T> input) {
            T value = input.get(name);
            if (value == null) {
                return required
                        ? DataResult.error(() -> ErrorPaths.line(name, "missing required field"))
                        : DataResult.success(defaultValue);
            }
            return codec.parse(ops, value);
        }

        @Override
        public <T> RecordBuilder<T> encode(A input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            if (!required && Objects.equals(input, defaultValue)) return prefix;
            return prefix.add(name, codec.encodeStart(ops, input));
        }

        @Override
        public String toString() {
            return "Field[" + name + "]";
        }
    }
}
