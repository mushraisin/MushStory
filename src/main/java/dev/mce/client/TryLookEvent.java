package dev.mce.client;

import dev.mce.data.model.NpcDef;
import java.util.Map;
import net.neoforged.bus.api.Event;

/** In a preview of the editor somebody has changed clothes (D268): who wears what now, nobody else does. */
public final class TryLookEvent extends Event {
    private final Map<String, NpcDef.Model> all;

    /** @param all by the id of a character, or "mce:worn/..." for a player */
    public TryLookEvent(Map<String, NpcDef.Model> all) {
        this.all = all;
    }

    public Map<String, NpcDef.Model> all() {
        return all;
    }
}
