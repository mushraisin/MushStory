package dev.mce.data.model;

import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A {@link Play} that goes on for one player and is run by the part with the same name (D84): the client gets it whole,
 * so a new one needs no payload of its own.
 */
public sealed interface Own extends Play
        permits Own.Climb,
                Own.Hook,
                Own.Air,
                Own.Current,
                Own.Ride,
                Sleuth,
                Riddle,
                Realm,
                Hero,
                Inner,
                Horror,
                Hunted,
                Handlight,
                Lens,
                Handing,
                Errand,
                Chat,
                Unwatched,
                Glass,
                Endless,
                Wounds,
                Dream,
                Hunger,
                Bag,
                Camp,
                Far,
                Atlas,
                Reel,
                Grow,
                Ground,
                Force,
                Defend,
                Happening,
                Terrain,
                Power,
                Money,
                Journey.Skip,
                Crossing,
                Roles,
                Paneled,
                Show {
    /** False ends it. */
    default boolean on() {
        return true;
    }

    /** True when "off" is remembered, as something of the game would begin again by itself. */
    default boolean stays() {
        return false;
    }

    /** This "off" is for every one of the player, whatever they are called. */
    default boolean endsAll() {
        return false;
    }

    /** Several with different names go on side by side. */
    default String name() {
        return "";
    }

    /**
     * The player climbs walls by hand.
     *
     * @param seconds how long the hands hold
     * @param only a block or a #tag; without it any wall
     */
    record Climb(boolean on, double seconds, Optional<String> only) implements Own {
        public String type() {
            return "climb";
        }
    }

    /**
     * A hook on a rope.
     *
     * @param pull it pulls the player there; else they swing on it
     * @param item it has to be with the player
     */
    record Hook(boolean on, double length, boolean pull, Optional<String> only, Optional<ResourceLocation> item)
            implements Own {
        public String type() {
            return "hook";
        }

        @Override
        public void look(Seen s) {
            item.ifPresent(i -> s.item("item", i));
        }
    }

    /** How long the player bears it under water; the game itself gives 15 seconds. */
    record Air(boolean on, double seconds) implements Own {
        public String type() {
            return "air";
        }
    }

    /**
     * A stream or a wind along a way.
     *
     * @param power blocks a second
     * @param water only who is in water is carried
     */
    record Current(
            boolean on, String name, List<V3> path, Optional<String> anchor, double width, double power, boolean water)
            implements Own {
        public String type() {
            return "current";
        }

        @Override
        public void look(Seen s) {
            if (on && path.size() < 2) s.error("path", "way_short", "a stream needs a way of two points or more");
        }
    }

    /**
     * The player is carried along a way.
     *
     * @param carrier any entity, or "rope": hanging on a rope
     * @param width how far to each side the player can steer
     * @param npc who goes with them
     */
    record Ride(
            List<V3> path,
            Optional<String> anchor,
            String carrier,
            double speed,
            double width,
            Optional<ResourceLocation> npc,
            List<Action> then)
            implements Own {
        public static final String ROPE = "rope";

        public String type() {
            return "ride";
        }

        @Override
        public void look(Seen s) {
            npc.ifPresent(n -> s.npc("npc", n));
            s.actions("then", then);
            if (!carrier.equals(ROPE) && ResourceLocation.tryParse(carrier) == null)
                s.error("carrier", "invalid_value", "an entity or \"rope\"");
        }
    }
}
