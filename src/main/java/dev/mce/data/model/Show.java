package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.Locale;

/** How the story shows itself (D92). */
public sealed interface Show extends Own {
    /**
     * The windows of the game part look like this for one player until another action changes it.
     *
     * @param style one of {@code look/styles}
     */
    record Style(boolean on, String style) implements Show {
        public String type() {
            return "style";
        }

        @Override
        public void look(Seen s) {
            if (on && style.isBlank()) s.error("style", "missing", "which style");
        }
    }

    /**
     * What is at the bottom of the screen: health, food, the things at hand (D101).
     *
     * @param level the experience
     * @param quiet it goes away while nothing happens to it
     */
    record Belt(Kind look, boolean health, boolean food, boolean items, boolean level, boolean quiet) implements Show {
        public static final Belt USUAL = new Belt(Kind.GLASS, true, true, true, true, false);

        public String type() {
            return "belt";
        }
    }

    /**
     * The sky, the clouds and the light of the world (D198); each from 0, as the game has it, to 1.
     *
     * @param sky its colours by the hour and the weather
     * @param clouds how many there are on a usual day
     * @param shadows how dark the shadows of the sun are
     * @param glare how much the sun shines into the eye
     * @param lamps how strong the coloured light of torches, lanterns, lava is
     * @param soft how far the flat light the game gives around them goes away, so that theirs with its shadows is seen (D235)
     * @param water waves, the sky and the shores in the water, and sparks of the sun (D213)
     * @param hue the colours of the whole picture
     */
    record Outdoors(boolean on, boolean sky, double clouds, double shadows, double glare, double lamps, double soft, double water, Hue hue)
            implements Show {
        public static final Outdoors USUAL = new Outdoors(true, true, 0.42, 0, 0.6, 1, 1, 0, Hue.USUAL);

        Outdoors(boolean sky, double clouds, double shadows, double glare, double lamps, double soft, double water, Tone tone) {
            this(sky, sky, clouds, shadows, glare, lamps, soft, water, new Hue(tone, 0, 0, 0, 0));
        }

        public String type() {
            return "outdoors";
        }
    }

    /**
     * The colours of the picture (D213): a ready tone, and how far from it, each from -1 to 1.
     *
     * @param bright how light the dark parts are, as the brightness of the game does it
     */
    record Hue(Tone tone, double bright, double contrast, double colour, double warm) {
        public static final Hue USUAL = new Hue(Tone.FILM, 0, 0, 0, 0);
    }

    enum Tone {
        /** As the game has it. */
        GAME,
        FILM,
        WARM,
        COLD,
        RICH,
        SOFT,
        DARK,
        OLD;

        public final String id = name().toLowerCase(Locale.ROOT);
        static final Codec<Tone> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** The same in a word, for the rules of a story. */
    enum Weather {
        OFF("off", new Outdoors(false, 0, 0, 0, 0, 0, 0, Tone.GAME)),
        SKY("sky", new Outdoors(true, 0.42, 0, 0.6, 0, 0, 0, Tone.GAME)),
        USUAL("usual", Outdoors.USUAL),
        STRONG("strong", new Outdoors(true, 0.5, 0.85, 0.9, 1, 1, 1, Tone.RICH));

        public final String id;
        private final Outdoors rules;

        Weather(String id, Outdoors rules) {
            this.id = id;
            this.rules = rules;
        }

        public Outdoors rules() {
            return rules;
        }

        static final Codec<Weather> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    enum Kind {
        /** The heart of glass and the lantern with a case or with a rail; as the game has it; nothing at all. */
        GLASS,
        RAIL,
        GAME,
        NONE;

        public final String id = name().toLowerCase(Locale.ROOT);
        static final Codec<Kind> CODEC = Primitives.enumOf(values(), o -> o.id);

        /** For the rules of a story. */
        public Belt rules() {
            return this == GLASS ? Belt.USUAL : new Belt(this, true, true, true, true, false);
        }
    }
}
