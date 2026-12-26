package dev.mce.data.codec;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;

/** Leaf codecs shared by all schemas. Every failure message is a path-less error line. */
public final class Primitives {
    private static final Pattern LOCAL_ID = Pattern.compile("[a-z0-9_]+");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.\\-]+");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    private Primitives() {}

    public static final Codec<ResourceLocation> ID = Codec.STRING.comapFlatMap(
            s -> {
                ResourceLocation id = ResourceLocation.tryParse(s);
                return id != null && s.indexOf(':') > 0
                        ? DataResult.success(id)
                        : DataResult.error(
                                () -> ErrorPaths.line("", "invalid id '" + s + "', expected namespace:path"));
            },
            ResourceLocation::toString);

    /** Node, key, actor and option ids local to one file. */
    public static final Codec<String> LOCAL = pattern(LOCAL_ID, "local id ([a-z0-9_])");

    /** The name of an anchor, or a place the mod has written out itself: {@code #x,y,z,yaw,dimension}. */
    public static final Codec<String> ANCHOR =
            pattern(Pattern.compile("[a-z0-9_]+|#(-?[0-9.E-]+,){4}[a-z0-9_.:/-]+"), "name of a place ([a-z0-9_])");

    /** Translation key; text is never inline (DATA_FORMAT §1). */
    public static final Codec<String> TEXT_KEY = pattern(KEY, "translation key");

    public static final Codec<Integer> TICKS = intRange(0, Integer.MAX_VALUE);

    public static final Codec<Integer> COLOR_RGB = Codec.STRING.comapFlatMap(
            s -> COLOR.matcher(s).matches()
                    ? DataResult.success(Integer.parseInt(s.substring(1), 16))
                    : DataResult.error(() -> ErrorPaths.line("", "invalid colour '" + s + "', expected #rrggbb")),
            c -> String.format("#%06x", c));

    public static Codec<Integer> intRange(int min, int max) {
        return Codec.INT.flatXmap(v -> checkRange(v, min, max), DataResult::success);
    }

    public static Codec<Double> doubleRange(double min, double max) {
        return Codec.DOUBLE.flatXmap(v -> checkRange(v, min, max), DataResult::success);
    }

    public static Codec<Float> floatRange(float min, float max) {
        return Codec.FLOAT.flatXmap(v -> checkRange(v, min, max), DataResult::success);
    }

    private static <N extends Number & Comparable<N>> DataResult<N> checkRange(N v, N min, N max) {
        return v.compareTo(min) >= 0 && v.compareTo(max) <= 0
                ? DataResult.success(v)
                : DataResult.error(() -> ErrorPaths.line("", "value " + v + " outside " + min + ".." + max));
    }

    public static Codec<String> pattern(Pattern pattern, String what) {
        return Codec.STRING.flatXmap(
                s -> pattern.matcher(s).matches()
                        ? DataResult.success(s)
                        : DataResult.error(() -> ErrorPaths.line("", "invalid " + what + " '" + s + "'")),
                DataResult::success);
    }

    /** Enum codec using an explicit serialised name per constant. */
    public static <E extends Enum<E>> Codec<E> enumOf(E[] values, Function<E, String> name) {
        return enumOf(values, name, Map.of());
    }

    /** @param old what some of them were called before; still read, never written */
    public static <E extends Enum<E>> Codec<E> enumOf(E[] values, Function<E, String> name, Map<String, E> old) {
        Map<String, E> byName = Arrays.stream(values).collect(Collectors.toMap(name, e -> e));
        String allowed = String.join("|", byName.keySet().stream().sorted().toList());
        return Codec.STRING.comapFlatMap(
                s -> {
                    E e = byName.getOrDefault(s, old.get(s));
                    return e != null
                            ? DataResult.success(e)
                            : DataResult.error(
                                    () -> ErrorPaths.line("", "unknown value '" + s + "', expected " + allowed));
                },
                name);
    }
}
