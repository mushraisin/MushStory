package dev.mce.client;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

/**
 * Asks the client layer for the texture of a story skin; the editor posts it to show a character.
 * There is no answer while the picture is still on its way from the server.
 */
public final class SkinEvent extends Event {
    private final String skin;
    private ResourceLocation texture;

    public SkinEvent(String skin) {
        this.skin = skin;
    }

    public String skin() {
        return skin;
    }

    public void answer(ResourceLocation texture) {
        this.texture = texture;
    }

    /** Null while it is not known. */
    public ResourceLocation texture() {
        return texture;
    }
}
