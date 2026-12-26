package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A part of the story told as a comic (D108).
 *
 * @param style how pictures are drawn; by itself one that suits the windows
 */
public record Comic(List<Panel> panels, Optional<Style> style, List<Action> then) implements Reel {
    public enum Style {
        /** Blue night with warm lights. */
        NIGHT("night"),
        /** Colours with thick lines. */
        INK("ink"),
        /** Black and white, only red stays. */
        NOIR("noir"),
        /** An old page. */
        PAPER("paper"),
        /** The picture as it is. */
        PLAIN("plain");

        public final String id;

        Style(String id) {
            this.id = id;
        }

        static final Codec<Style> CODEC = Primitives.enumOf(values(), s -> s.id);
    }

    public enum Size {
        /** A third of a row. */
        SMALL("small"),
        /** Two thirds. */
        WIDE("wide"),
        ROW("row"),
        PAGE("page");

        public final String id;

        Size(String id) {
            this.id = id;
        }

        static final Codec<Size> CODEC = Primitives.enumOf(values(), s -> s.id);
    }

    public enum Kind {
        SAY("say"),
        THINK("think"),
        SHOUT("shout"),
        /** Words of the one who tells the story. */
        BOX("box"),
        /** A large sound: "BANG". */
        BOOM("boom");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        static final Codec<Kind> CODEC = Primitives.enumOf(values(), k -> k.id);
    }

    /**
     * Words in a picture.
     *
     * @param at the middle of them: 0, 0 is the upper left corner of the picture and 1, 1 the lower right one
     * @param to where the tail of the bubble points
     */
    public record Words(String text, Kind kind, Optional<List<Double>> at, Optional<List<Double>> to) {
        static final Codec<Words> CODEC = StrictCodec.of(RecordCodecBuilder.<Words>mapCodec(i -> i.group(
                        req("text", Primitives.TEXT_KEY).forGetter(Words::text),
                        opt("kind", Kind.CODEC, Kind.SAY).forGetter(Words::kind),
                        opt("at", TWO).forGetter(Words::at),
                        opt("to", TWO).forGetter(Words::to))
                .apply(i, Words::new)));
    }

    /**
     * @param shift which part of the picture is seen: -1 is the left or the upper side, 1 the right or the lower one
     * @param turn a new page begins with it
     */
    public record Panel(
            Optional<ResourceLocation> picture,
            Size size,
            double zoom,
            Optional<List<Double>> shift,
            List<Words> words,
            Optional<ResourceLocation> sound,
            double shake,
            boolean turn) {
        static final Codec<Panel> CODEC = StrictCodec.of(RecordCodecBuilder.<Panel>mapCodec(i -> i.group(
                        opt("picture", Primitives.ID).forGetter(Panel::picture),
                        opt("size", Size.CODEC, Size.SMALL).forGetter(Panel::size),
                        opt("zoom", Primitives.doubleRange(1, 4), 1.0).forGetter(Panel::zoom),
                        opt("shift", TWO).forGetter(Panel::shift),
                        opt("words", IndexedListCodec.of(Words.CODEC, 0, 8), List.<Words>of())
                                .forGetter(Panel::words),
                        opt("sound", Primitives.ID).forGetter(Panel::sound),
                        opt("shake", Primitives.doubleRange(0, 1), 0.0).forGetter(Panel::shake),
                        opt("turn", Codec.BOOL, false).forGetter(Panel::turn))
                .apply(i, Panel::new)));
    }

    private static final Codec<List<Double>> TWO = Codec.doubleRange(-2, 3).listOf(2, 2);

    static final com.mojang.serialization.MapCodec<Comic> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("panels", IndexedListCodec.of(Panel.CODEC, 0, 60), List.<Panel>of())
                            .forGetter(Comic::panels),
                    opt("style", Style.CODEC).forGetter(Comic::style),
                    opt(
                                    "then",
                                    IndexedListCodec.of(Codec.lazyInitialized(() -> Action.CODEC), 0, 64),
                                    List.<Action>of())
                            .forGetter(Comic::then))
            .apply(i, Comic::new));

    public String type() {
        return "comic";
    }

    @Override
    public void look(Seen s) {
        for (int i = 0; i < panels.size(); i++)
            for (int k = 0; k < panels.get(i).words.size(); k++)
                s.text(
                        "panels[" + i + "].words[" + k + "].text",
                        panels.get(i).words.get(k).text);
        s.actions("then", then);
    }
}
