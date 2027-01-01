package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;

/**
 * How free words lie on the screen (DATA_FORMAT §7.12): the same on every screen, whatever its size and its interface.
 *
 * @param at where they are, 0 to 1 from the left and from the top; what of them is there says {@code align}
 * @param size 1 is as large as words of the game on a screen of 270 points
 * @param gap between letters, in points of a letter
 * @param wide how much of the screen a line may take before it goes on below
 */
public record ScreenText(
        List<Double> at,
        double size,
        int color,
        Align align,
        Comes comes,
        int fadeIn,
        int fadeOut,
        double gap,
        double wide,
        boolean bold,
        boolean shade) {
    /** Largest and smallest letters. */
    public static final double LEAST = 0.5, MOST = 16;

    public static final int WHITE = 0xFFFFFF, SOON = 10;

    public enum Align {
        LEFT("left"),
        MIDDLE("middle"),
        RIGHT("right");

        public final String id;

        Align(String id) {
            this.id = id;
        }

        /** Which part of a line is left of its place. */
        public double part() {
            return ordinal() / 2.0;
        }
    }

    /** Places with a name, for where nothing can be pulled with the mouse. */
    public enum Place {
        MIDDLE("middle", 0.5, 0.5),
        HIGHER("higher", 0.5, 0.3),
        LOWER("lower", 0.5, 0.7),
        TOP("top", 0.5, 0.1),
        BOTTOM("bottom", 0.5, 0.8),
        TOP_LEFT("top_left", 0.05, 0.1),
        TOP_RIGHT("top_right", 0.95, 0.1),
        BOTTOM_LEFT("bottom_left", 0.05, 0.8),
        BOTTOM_RIGHT("bottom_right", 0.95, 0.8);

        public final String id;
        final List<Double> at;

        Place(String id, double x, double y) {
            this.id = id;
            at = List.of(x, y);
        }
    }

    /** Two shares of the screen, or the name of a place. */
    private static final Codec<List<Double>> AT = Codec.either(
                    Primitives.enumOf(Place.values(), p -> p.id), IndexedListCodec.of(Primitives.doubleRange(0, 1), 2, 2))
            .xmap(e -> e.map(p -> p.at, l -> l), Either::right);

    /** How they come. */
    public enum Comes {
        FADE("fade"),
        LETTERS("letters"),
        RISE("rise"),
        GROW("grow");

        public final String id;

        Comes(String id) {
            this.id = id;
        }
    }

    public static final MapCodec<ScreenText> MAP = RecordCodecBuilder.<ScreenText>mapCodec(i -> i.group(
                    opt("at", AT, Place.MIDDLE.at).forGetter(ScreenText::at),
                    opt("size", Primitives.doubleRange(LEAST, MOST), 2.0).forGetter(ScreenText::size),
                    opt("color", Primitives.COLOR_RGB, WHITE).forGetter(ScreenText::color),
                    opt("align", Primitives.enumOf(Align.values(), a -> a.id), Align.MIDDLE).forGetter(ScreenText::align),
                    opt("comes", Primitives.enumOf(Comes.values(), c -> c.id), Comes.FADE).forGetter(ScreenText::comes),
                    opt("fadeIn", Primitives.intRange(0, 1200), SOON).forGetter(ScreenText::fadeIn),
                    opt("fadeOut", Primitives.intRange(0, 1200), SOON).forGetter(ScreenText::fadeOut),
                    opt("gap", Primitives.doubleRange(0, 20), 0.0).forGetter(ScreenText::gap),
                    opt("wide", Primitives.doubleRange(0.1, 1), 0.9).forGetter(ScreenText::wide),
                    opt("bold", Codec.BOOL, false).forGetter(ScreenText::bold),
                    opt("shade", Codec.BOOL, true).forGetter(ScreenText::shade))
            .apply(i, ScreenText::new));
}
