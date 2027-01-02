package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** The land itself moves (D280): a wave runs through it, or it opens. */
public sealed interface Terrain extends Own {
    /** Blocks it is taken from. */
    Optional<String> anchor();

    /**
     * The ground rises and falls in a ring that runs away from a place, and may leave other ground behind it.
     *
     * @param radius so far it runs, in blocks
     * @param speed blocks in a second
     * @param height how high the ground rises at the place; it is lower farther away
     * @param times so many waves, one after another
     * @param gap seconds between them
     * @param inward it comes from afar to the place
     * @param block what natural ground becomes behind the first one
     * @param plants what grows on it then, here and there
     * @param thick on how much of the ground, 0 to 1
     * @param throwing whoever stands there is thrown up
     * @param harm half hearts taken from whoever it passes under
     */
    record Wave(
            V3 at,
            Optional<String> anchor,
            double radius,
            double speed,
            double height,
            int times,
            double gap,
            boolean inward,
            Optional<ResourceLocation> block,
            List<ResourceLocation> plants,
            double thick,
            boolean throwing,
            double harm,
            List<Action> then)
            implements Terrain {
        /** Blocks from where the ground begins to rise to where it lies again. */
        public static final double WIDE = 6;

        @Override
        public String type() {
            return "land_wave";
        }

        @Override
        public String name() {
            return anchor.orElse("") + at;
        }

        /** Ticks until the last of them is through. */
        public int lasts() {
            return (int) Math.ceil((radius + WIDE) / speed * 20) + begins(times - 1);
        }

        /** The tick when one of them sets out. */
        public int begins(int which) {
            return (int) Math.round(which * gap * 20);
        }

        /** Where the front of one is at a tick, in blocks from the place. */
        public double front(int which, double tick) {
            double far = (tick - begins(which)) / 20 * speed;
            return inward ? radius - far : far;
        }

        /** How far the ground has risen so far from the place, 0 to 1 of the height. */
        public double lift(double front, double far) {
            double in = (inward ? far - front : front - far) / WIDE;
            if (in <= 0 || in >= 1 || far > radius) return 0;
            double s = Math.sin(Math.PI * in);
            return s * s * (1 - 0.6 * far / radius);
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    /**
     * The ground opens along a line, and may close again.
     *
     * @param called by which it is closed
     * @param points along which it runs
     * @param width at the top, in the middle of it
     * @param seconds how long it takes to open or to close
     * @param inside what is on its floor; without it there is only the dark
     * @param fill so many blocks of that
     * @param open so many seconds later it closes by itself; 0 stays
     * @param close the one with this name closes, without a name all of the story
     * @param fell for whoever falls in
     */
    record Rift(
            String called,
            List<V3> points,
            Optional<String> anchor,
            double width,
            int depth,
            double seconds,
            Optional<ResourceLocation> inside,
            int fill,
            double open,
            boolean close,
            List<Action> fell,
            List<Action> then)
            implements Terrain {
        @Override
        public String type() {
            return "rift";
        }

        @Override
        public String name() {
            return called;
        }

        @Override
        public void look(Seen s) {
            if (!close && points.size() < 2) s.error("points", "way_short", "a rift needs a way of two points or more");
            s.actions("fell", fell);
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "land_wave",
                        RecordCodecBuilder.<Wave>mapCodec(i -> i.group(
                                        opt("at", V3.CODEC, V3.ZERO).forGetter(Wave::at),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Wave::anchor),
                                        opt("radius", Primitives.doubleRange(4, 64), 32.0).forGetter(Wave::radius),
                                        opt("speed", Primitives.doubleRange(2, 40), 12.0).forGetter(Wave::speed),
                                        opt("height", Primitives.doubleRange(0, 4), 1.2).forGetter(Wave::height),
                                        opt("times", Primitives.intRange(1, 10), 1).forGetter(Wave::times),
                                        opt("gap", Primitives.doubleRange(0.5, 20), 1.5).forGetter(Wave::gap),
                                        opt("inward", Codec.BOOL, false).forGetter(Wave::inward),
                                        opt("block", Primitives.ID).forGetter(Wave::block),
                                        opt("plants", IndexedListCodec.of(Primitives.ID, 0, 12), List.<ResourceLocation>of()).forGetter(Wave::plants),
                                        opt("thick", Primitives.doubleRange(0.01, 1), 0.3).forGetter(Wave::thick),
                                        opt("throws", Codec.BOOL, true).forGetter(Wave::throwing),
                                        opt("harm", Primitives.doubleRange(0, 40), 0.0).forGetter(Wave::harm),
                                        opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Wave::then))
                                .apply(i, Wave::new)))
                .add(
                        "rift",
                        RecordCodecBuilder.<Rift>mapCodec(i -> i.group(
                                        opt("name", Codec.STRING, "").forGetter(Rift::called),
                                        opt("points", IndexedListCodec.of(V3.CODEC, 0, 24), List.<V3>of()).forGetter(Rift::points),
                                        opt("anchor", Primitives.ANCHOR).forGetter(Rift::anchor),
                                        opt("width", Primitives.doubleRange(1, 16), 4.0).forGetter(Rift::width),
                                        opt("depth", Primitives.intRange(2, 48), 14).forGetter(Rift::depth),
                                        opt("seconds", Primitives.doubleRange(0, 60), 5.0).forGetter(Rift::seconds),
                                        opt("inside", Primitives.ID).forGetter(Rift::inside),
                                        opt("fill", Primitives.intRange(1, 40), 2).forGetter(Rift::fill),
                                        opt("open", Primitives.doubleRange(0, 3600), 0.0).forGetter(Rift::open),
                                        opt("close", Codec.BOOL, false).forGetter(Rift::close),
                                        opt("fell", KitCodecs.NESTED, List.<Action>of()).forGetter(Rift::fell),
                                        opt("then", KitCodecs.NESTED, List.<Action>of()).forGetter(Rift::then))
                                .apply(i, Rift::new)));
    }
}
