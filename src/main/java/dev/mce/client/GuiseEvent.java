package dev.mce.client;

import java.util.UUID;
import net.neoforged.bus.api.Event;

/** Asks which character of the story a player is now (D91). */
public final class GuiseEvent extends Event {
    private final UUID player;
    private NpcLookEvent.Look look;

    public GuiseEvent(UUID player) {
        this.player = player;
    }

    public UUID player() {
        return player;
    }

    public void answer(NpcLookEvent.Look look) {
        this.look = look;
    }

    /** Null when they are themselves. */
    public NpcLookEvent.Look look() {
        return look;
    }
}
