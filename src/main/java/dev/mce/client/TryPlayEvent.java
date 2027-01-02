package dev.mce.client;

import net.neoforged.bus.api.Event;

/** A mechanic is shown in the world while its author makes it (D269), as if the server had told of it. */
public final class TryPlayEvent extends Event {
    private final String part, json;
    private final boolean on;

    public TryPlayEvent(String part, boolean on, String json) {
        this.part = part;
        this.on = on;
        this.json = json;
    }

    public String part() {
        return part;
    }

    public boolean on() {
        return on;
    }

    public String json() {
        return json;
    }
}
