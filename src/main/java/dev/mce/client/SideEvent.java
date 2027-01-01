package dev.mce.client;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** A self-test wants a page of the list at the side of the editors; cancelled by the editor when it opens it (D230). */
public final class SideEvent extends Event implements ICancellableEvent {
    private final String page;

    /** @param page of the list, or kind and id of a document */
    public SideEvent(String page) {
        this.page = page;
    }

    public String page() {
        return page;
    }
}
