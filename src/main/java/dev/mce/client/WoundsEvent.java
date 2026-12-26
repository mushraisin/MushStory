package dev.mce.client;

import java.util.UUID;
import net.neoforged.bus.api.Event;

/** Asks how badly a player is hurt (D96), part by part as in {@code Wounds.Part.EACH}. */
public final class WoundsEvent extends Event {
    /**
     * One part of the body.
     *
     * @param level 0 to 3
     * @param held so much of the wound only a medicine holds back
     * @param kind as in {@code Wounds.Kind}
     * @param cloth what is on it, as in {@code Wounds.Cloth}; 0 is nothing
     * @param much 1 to 4: how much of it is on already
     * @param holds ticks until the wound opens again
     * @param clean it is washed
     */
    public record Spot(int level, int held, int kind, int cloth, int much, int holds, boolean clean) {
        public boolean open() {
            return level + held > 0;
        }

        public Spot with(int cloth, int much) {
            return new Spot(level, held, kind, cloth, much, holds, clean);
        }
    }

    public record State(Spot[] parts, boolean numb) {}

    private final UUID player;
    private State state;

    public WoundsEvent(UUID player) {
        this.player = player;
    }

    public UUID player() {
        return player;
    }

    public void answer(State state) {
        this.state = state;
    }

    /** Null when nothing is to be seen. */
    public State state() {
        return state;
    }
}
