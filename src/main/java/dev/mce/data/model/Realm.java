package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** The world around the player changes (D88): its hour, a day again and again, a second world, places, disasters. */
public sealed interface Realm extends Own {
    /**
     * The hours fly until it is {@code to} o'clock.
     *
     * @param seconds how long it takes; 0 at once
     * @param stay the clock stands still afterwards; false lets it go on, without it nothing changes
     */
    record Time(double to, double seconds, Optional<Boolean> stay, List<Action> then) implements Realm {
        public String type() {
            return "time";
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    /**
     * The same hours again and again, until the story ends it.
     *
     * @param from the hour it begins with; without it the hour it is
     * @param to when the time goes back
     * @param pos where the player stands then; without it where they stood at the beginning
     * @param death it also goes back when the player would die
     * @param items the player has again what they had
     * @param world blocks and characters the story has moved are back
     * @param forget variables and quests that are as in the beginning
     * @param again runs after each time
     */
    record Loop(
            boolean on,
            String name,
            Optional<Double> from,
            double to,
            Optional<V3> pos,
            Optional<String> anchor,
            boolean death,
            boolean items,
            boolean world,
            List<ResourceLocation> forget,
            List<Action> again)
            implements Realm {
        public String type() {
            return "loop";
        }

        @Override
        public void look(Seen s) {
            s.actions("again", again);
        }
    }

    /**
     * Two places built alike; a key takes the player to the same spot of the other one.
     *
     * @param anchor the middle of the first
     * @param other the middle of the second
     * @param key the player goes there when they want; else only the story does it
     * @param look the picture in the second one
     * @param swap the story takes the player over now
     */
    record Twin(
            boolean on,
            String name,
            Optional<String> anchor,
            Optional<String> other,
            double radius,
            boolean key,
            Optional<Enums.Look> look,
            boolean swap)
            implements Realm {
        public String type() {
            return "twin";
        }

        @Override
        public void look(Seen s) {
            if (on && !swap && anchor.isEmpty()) s.error("anchor", "missing", "two places are needed");
            if (on && !swap && other.isEmpty()) s.error("other", "missing", "two places are needed");
        }
    }

    /**
     * A saved place comes in the world.
     *
     * @param build a file of the story made by "Save a place"
     * @param anchor it comes to the same spot of this one; without it where it was saved
     * @param how the way its blocks come
     * @param gone the other way round: what stands there goes away
     */
    record Build(
            ResourceLocation build,
            V3 pos,
            Optional<String> anchor,
            double seconds,
            How how,
            boolean air,
            boolean gone,
            List<Action> then)
            implements Realm {
        public String type() {
            return "build";
        }

        /** Several places change side by side. */
        @Override
        public String name() {
            return build + anchor.orElse("");
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    /** In which order the blocks of a place come. */
    enum How {
        RISE("rise"),
        FALL("fall"),
        SPREAD("spread"),
        /** From the side where the player stands. */
        SWEEP("sweep"),
        RANDOM("random"),
        ONCE("once"),
        /** Each block when nobody looks at it. */
        UNSEEN("unseen");

        public final String id;

        How(String id) {
            this.id = id;
        }

        public static final Codec<How> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /**
     * Bad weather of the story, for this player.
     *
     * @param power 0 to 1
     * @param seconds 0 until the story ends it
     * @param harm it hurts who stands in it
     * @param covers how many layers of snow, sand or ash it leaves on the ground (D135), 0: none; meteors burn the ground
     * @param stays the ground does not become as it was after it
     */
    record Disaster(
            boolean on,
            Kind kind,
            double power,
            double seconds,
            boolean harm,
            int covers,
            boolean stays,
            List<Action> then)
            implements Realm {
        public String type() {
            return "disaster";
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    enum Kind {
        STORM("storm"),
        QUAKE("quake"),
        METEORS("meteors"),
        FOG("fog"),
        ASH("ash"),
        BLIZZARD("blizzard"),
        SAND("sand"),
        ECLIPSE("eclipse");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        public static final Codec<Kind> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
