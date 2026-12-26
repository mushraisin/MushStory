package dev.mce.client;

import net.neoforged.bus.api.Event;

/** Asks the client layer which scene an author has stopped (D189); the editor posts it to open that scene right there. */
public final class SceneNowEvent extends Event {
    private String scene;
    private int tick;

    public void answer(String scene, int tick) {
        this.scene = scene;
        this.tick = tick;
    }

    /** Null when no scene stands still. */
    public String scene() {
        return scene;
    }

    public int tick() {
        return tick;
    }
}
