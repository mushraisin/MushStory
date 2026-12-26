package dev.mce.client;

import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.Event;

/** What a thing before the eyes changes in the sight of the player (D115). */
public abstract class SightEvent extends Event {
    /** Asks how much dark places are lit, 0 to 1. */
    public static final class Dark extends SightEvent {
        public float much;
    }

    /** Asks whether the usual hint at somebody is left out. */
    public static final class Prompt extends SightEvent {
        public final Entity who;
        public boolean hidden;

        public Prompt(Entity who) {
            this.who = who;
        }
    }

    /** Asks whether somebody is seen at all now. */
    public static final class Seen extends SightEvent {
        public final Entity who;
        public boolean hidden;

        public Seen(Entity who) {
            this.who = who;
        }
    }
}
