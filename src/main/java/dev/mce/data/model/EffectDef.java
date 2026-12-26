package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * An effect of many small pictures (D61, DATA_FORMAT §9b): fire, magic, snow. Lengths are blocks, speeds are
 * blocks per second, places are forward, up, right.
 *
 * @param ticks for how long new pictures come; the last ones live on after it
 */
public record EffectDef(int ticks, List<Layer> layers) {
    public static final EffectDef NOTHING = new EffectDef(1, List.of());

    /** The order is that of the cells in textures/effect/shapes.png. */
    public enum Shape {
        SOFT("soft"),
        DOT("dot"),
        STAR("star"),
        RING("ring"),
        SMOKE("smoke"),
        FLAME("flame"),
        LEAF("leaf"),
        FLAKE("flake"),
        HEART("heart"),
        DROP("drop"),
        NOTE("note"),
        STREAK("streak"),
        BUBBLE("bubble"),
        SQUARE("square"),
        CROSS("cross"),
        PETAL("petal");

        public final String id;

        Shape(String id) {
            this.id = id;
        }

        public static final Codec<Shape> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Area {
        BALL("ball"),
        BOX("box"),
        RING("ring");

        public final String id;

        Area(String id) {
            this.id = id;
        }

        public static final Codec<Area> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** One kind of pictures in it. */
    public record Layer(Look look, Birth birth, Motion motion) {
        static final Codec<Layer> CODEC = StrictCodec.of(RecordCodecBuilder.<Layer>mapCodec(i -> i.group(
                        Look.MAP.forGetter(Layer::look),
                        Birth.MAP.forGetter(Layer::birth),
                        Motion.MAP.forGetter(Layer::motion))
                .apply(i, Layer::new)));

        /** The longest one of them can live. */
        public double longest() {
            return birth.life * 1.2;
        }
    }

    /**
     * @param picture a PNG of the story instead of the shape
     * @param colorEnd,sizeEnd what it has become at the end of its life
     * @param spin degrees per second
     * @param glow light in the dark, and it adds up where many meet
     * @param flat lies on the ground and does not face the viewer
     * @param frames so many pictures stand under each other in {@code picture}; they change like wings that beat
     */
    public record Look(
            Shape shape,
            Optional<ResourceLocation> picture,
            int color,
            Optional<Integer> colorEnd,
            double alpha,
            double size,
            Optional<Double> sizeEnd,
            double spin,
            boolean glow,
            boolean flat,
            int frames) {
        static final MapCodec<Look> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("shape", Shape.CODEC, Shape.SOFT).forGetter(Look::shape),
                        opt("picture", Primitives.ID).forGetter(Look::picture),
                        opt("color", Primitives.COLOR_RGB, 0xFFFFFF).forGetter(Look::color),
                        opt("colorEnd", Primitives.COLOR_RGB).forGetter(Look::colorEnd),
                        opt("alpha", Primitives.doubleRange(0, 1), 1.0).forGetter(Look::alpha),
                        opt("size", Primitives.doubleRange(0, 16), 0.2).forGetter(Look::size),
                        opt("sizeEnd", Primitives.doubleRange(0, 16)).forGetter(Look::sizeEnd),
                        opt("spin", Primitives.doubleRange(-3600, 3600), 0.0).forGetter(Look::spin),
                        opt("glow", Codec.BOOL, false).forGetter(Look::glow),
                        opt("flat", Codec.BOOL, false).forGetter(Look::flat),
                        opt("frames", Primitives.intRange(1, 16), 1).forGetter(Look::frames))
                .apply(i, Look::new));
    }

    /**
     * @param count how many come in a second; all at one moment when {@code burst}
     * @param every a burst comes again after so many ticks
     * @param area how large the place is where they come from
     */
    public record Birth(int count, boolean burst, Optional<Integer> every, int delay, int life, Area from, V3 area) {
        static final MapCodec<Birth> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("count", Primitives.intRange(1, 400), 20).forGetter(Birth::count),
                        opt("burst", Codec.BOOL, false).forGetter(Birth::burst),
                        opt("every", Primitives.intRange(1, 1200)).forGetter(Birth::every),
                        opt("delay", Primitives.intRange(0, 1200), 0).forGetter(Birth::delay),
                        opt("life", Primitives.intRange(1, 600), 20).forGetter(Birth::life),
                        opt("from", Area.CODEC, Area.BALL).forGetter(Birth::from),
                        opt("area", V3.CODEC, V3.ZERO).forGetter(Birth::area))
                .apply(i, Birth::new));
    }

    /**
     * @param way where all of them go
     * @param wild how fast each goes its own way besides
     * @param out away from the middle, or to it when below zero
     * @param fall how strongly they are pulled down, or up when below zero
     * @param swirl turns round the middle per second
     * @param slow how much the air holds them back
     * @param sway how far they swing to the sides
     * @param follow they move along with what the effect is on, and do not stay behind it
     */
    public record Motion(
            V3 way, double wild, double out, double fall, double swirl, double slow, double sway, boolean follow) {
        static final MapCodec<Motion> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                        opt("way", V3.CODEC, V3.ZERO).forGetter(Motion::way),
                        opt("wild", Primitives.doubleRange(0, 60), 0.0).forGetter(Motion::wild),
                        opt("out", Primitives.doubleRange(-60, 60), 0.0).forGetter(Motion::out),
                        opt("fall", Primitives.doubleRange(-60, 60), 0.0).forGetter(Motion::fall),
                        opt("swirl", Primitives.doubleRange(-20, 20), 0.0).forGetter(Motion::swirl),
                        opt("slow", Primitives.doubleRange(0, 20), 0.0).forGetter(Motion::slow),
                        opt("sway", Primitives.doubleRange(0, 4), 0.0).forGetter(Motion::sway),
                        opt("follow", Codec.BOOL, false).forGetter(Motion::follow))
                .apply(i, Motion::new));
    }

    /** When nothing of it is left, if new ones come for {@code ticks}. */
    public double over(int ticks) {
        double last = 0;
        for (Layer l : layers) last = Math.max(last, Math.max(ticks, l.birth.delay) + l.longest());
        return last;
    }

    public static final Codec<EffectDef> CODEC = StrictCodec.of(RecordCodecBuilder.<EffectDef>mapCodec(i -> i.group(
                    opt("ticks", Primitives.intRange(1, 72000), 40).forGetter(EffectDef::ticks),
                    req("layers", IndexedListCodec.of(Layer.CODEC, 1, 12)).forGetter(EffectDef::layers))
            .apply(i, EffectDef::new)));
}
