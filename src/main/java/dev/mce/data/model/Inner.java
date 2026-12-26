package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What goes on inside the player (D94): fear and what it makes them see. */
public sealed interface Inner extends Own {
    /**
     * Fear grows in the dark and goes away in the light.
     *
     * @param add not zero: only so much more (or less) of it at once, everything else stays as it was
     * @param rise seconds in full darkness until it is complete; 0: the dark does not frighten
     * @param calm seconds in the light until it is gone; 0: it does not go away by itself
     * @param npc a character whose nearness frightens
     * @param monsters those of the game do, too
     * @param visions what the player sees and hears; empty: the usual ones
     * @param meter it is shown beside the hotbar
     * @param full runs each time it has become complete
     */
    record Fear(
            boolean on,
            double add,
            double rise,
            double calm,
            Optional<ResourceLocation> npc,
            boolean monsters,
            List<Vision> visions,
            boolean meter,
            List<Action> full)
            implements Inner {
        /** When the author has not named any. */
        private static final List<Vision> USUAL = List.of(
                Vision.of(Ghost.WHISPER, 35, 14),
                Vision.of(Ghost.EYES, 45, 11),
                Vision.of(Ghost.STEPS, 55, 20),
                Vision.of(Ghost.KNOCK, 65, 40),
                Vision.of(Ghost.FIGURE, 75, 30));

        public String type() {
            return "fear";
        }

        public List<Vision> seen() {
            return visions.isEmpty() ? USUAL : visions;
        }

        @Override
        public void look(Seen s) {
            npc.ifPresent(n -> s.npc("npc", n));
            for (int i = 0; i < visions.size(); i++) {
                String at = "visions[" + i + "].";
                Vision v = visions.get(i);
                v.npc.ifPresent(n -> s.npc(at + "npc", n));
                v.text.ifPresent(t -> s.text(at + "text", t));
                s.actions(at + "do", v.actions);
            }
            s.actions("full", full);
        }
    }

    /**
     * Something that is not there.
     *
     * @param from how much fear it needs, in percent
     * @param every seconds from one time to the next, more often the greater the fear
     * @param text what is whispered
     * @param npc who stands there; without it a dark double of the player
     * @param sound another sound instead of the usual one
     */
    record Vision(
            Ghost kind,
            int from,
            double every,
            Optional<String> text,
            Optional<ResourceLocation> npc,
            Optional<ResourceLocation> sound,
            List<Action> actions) {
        static Vision of(Ghost kind, int from, double every) {
            return new Vision(kind, from, every, Optional.empty(), Optional.empty(), Optional.empty(), List.of());
        }
    }

    enum Ghost {
        WHISPER("whisper"),
        EYES("eyes"),
        STEPS("steps"),
        KNOCK("knock"),
        FIGURE("figure"),
        /** Right behind the player, until they turn round. */
        BEHIND("behind"),
        /** Runs across the view. */
        SHADOW("shadow"),
        /** Fingers at the edge of the view. */
        HANDS("hands"),
        /** The light fails for a moment. */
        FLICKER("flicker"),
        /** The name of the player is called. */
        NAME("name"),
        BREATH("breath"),
        /** Only what the author has put into it. */
        OWN("own");

        public final String id;

        Ghost(String id) {
            this.id = id;
        }

        public static final Codec<Ghost> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
