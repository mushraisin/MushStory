package dev.mce.client;

import dev.mce.client.anim.ClientAnims;
import net.neoforged.bus.api.Event;

/** Asks the client layer for the animations of the stories; the editor posts it to show them on somebody. */
public final class AnimsEvent extends Event {
    private ClientAnims anims;

    public void answer(ClientAnims anims) {
        this.anims = anims;
    }

    public ClientAnims anims() {
        return anims;
    }
}
