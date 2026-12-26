package dev.mce.client;

import net.neoforged.bus.api.Event;

/** The world and the hand are drawn, the screen over them is not. */
public final class WorldDrawnEvent extends Event {
    private final float partial;

    public WorldDrawnEvent(float partial) {
        this.partial = partial;
    }

    public float partial() {
        return partial;
    }
}
