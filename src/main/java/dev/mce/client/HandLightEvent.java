package dev.mce.client;

import net.neoforged.bus.api.Event;

/** Asks how light the hands of the player are at least, 0 to 15 (D111). */
public final class HandLightEvent extends Event {
    public int light;
}
