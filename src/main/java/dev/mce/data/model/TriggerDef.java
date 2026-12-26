package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.codec.UnionCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;

/**
 * Something happens, and the story goes on (DATA_FORMAT §10). Shapes are anchor-local (D1).
 *
 * @param shape where; those that need no place happen anywhere without it (D132)
 * @param does what the player does, with {@code when: does}
 * @param of only this: what is done to, or what is carried
 * @param count how many times, or how many of it
 * @param hour with {@code when: hour}
 */
public record TriggerDef(
        Optional<Shape> shape,
        Optional<String> anchor,
        Enums.TriggerWhen when,
        Optional<Expr> require,
        Enums.TriggerRepeat repeat,
        Optional<Integer> cooldown,
        Optional<String> prompt,
        Optional<Deed.Does> does,
        Optional<String> of,
        int count,
        double hour,
        List<Action> actions) {

    public sealed interface Shape {}

    public record Box(V3 min, V3 max) implements Shape {
        static final Codec<Box> BODY = StrictCodec.of(RecordCodecBuilder.<Box>mapCodec(i -> i.group(
                        req("min", V3.CODEC).forGetter(Box::min),
                        req("max", V3.CODEC).forGetter(Box::max))
                .apply(i, Box::new)));
    }

    public record Sphere(V3 center, double radius) implements Shape {
        static final Codec<Sphere> BODY = StrictCodec.of(RecordCodecBuilder.<Sphere>mapCodec(i -> i.group(
                        req("center", V3.CODEC).forGetter(Sphere::center),
                        req("radius", Primitives.doubleRange(0.1, 256)).forGetter(Sphere::radius))
                .apply(i, Sphere::new)));
    }

    public static final Codec<Shape> SHAPE_CODEC = UnionCodec.<Shape>builder()
            .add("box", Box.class, req("box", Box.BODY))
            .add("sphere", Sphere.class, req("sphere", Sphere.BODY))
            .build();

    public static final Codec<TriggerDef> CODEC = StrictCodec.of(RecordCodecBuilder.<TriggerDef>mapCodec(i -> i.group(
                    opt("shape", SHAPE_CODEC).forGetter(TriggerDef::shape),
                    opt("anchor", Primitives.ANCHOR).forGetter(TriggerDef::anchor),
                    opt("when", Enums.TriggerWhen.CODEC, Enums.TriggerWhen.ENTER)
                            .forGetter(TriggerDef::when),
                    opt("require", ExprCodec.CODEC).forGetter(TriggerDef::require),
                    opt("repeat", Enums.TriggerRepeat.CODEC, Enums.TriggerRepeat.ONCE_PER_PLAYER)
                            .forGetter(TriggerDef::repeat),
                    opt("cooldown", Primitives.intRange(1, 1_728_000)).forGetter(TriggerDef::cooldown),
                    opt("prompt", Primitives.TEXT_KEY).forGetter(TriggerDef::prompt),
                    opt("does", Deed.Does.CODEC).forGetter(TriggerDef::does),
                    opt("of", Codec.STRING).forGetter(TriggerDef::of),
                    opt("count", Primitives.intRange(1, 100_000), 1).forGetter(TriggerDef::count),
                    opt("hour", Primitives.doubleRange(0, 24), 8.0).forGetter(TriggerDef::hour),
                    req("actions", IndexedListCodec.of(Action.CODEC, 1, 64)).forGetter(TriggerDef::actions))
            .apply(i, TriggerDef::new)));
}
