package dev.mce.runtime.npc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Which NPCs each player has been introduced to (DECISIONS D10). An NPC with an
 * {@code unknownName} shows that name ("Stranger") until the player is introduced. In memory
 * for now; saved with player data in M7.
 */
public final class Acquaintances {
    private final Map<UUID, Set<ResourceLocation>> known = new HashMap<>();
    private BiConsumer<UUID, ResourceLocation> listener = (p, n) -> {};

    /** Called after each new introduction (the NPC table of that player changes). */
    public void onReveal(BiConsumer<UUID, ResourceLocation> listener) {
        this.listener = listener;
    }

    public boolean knows(UUID player, ResourceLocation npc) {
        return known.getOrDefault(player, Set.of()).contains(npc);
    }

    /** Returns true if this was a new introduction. */
    public boolean reveal(UUID player, ResourceLocation npc) {
        boolean added = known.computeIfAbsent(player, k -> new HashSet<>()).add(npc);
        if (added) {
            dirty = true;
            listener.accept(player, npc);
        }
        return added;
    }

    public void forget(UUID player, ResourceLocation npc) {
        Set<ResourceLocation> s = known.get(player);
        if (s != null && s.remove(npc)) {
            dirty = true;
            listener.accept(player, npc);
        }
    }

    public void onServerStopped(ServerStoppedEvent event) {
        known.clear();
    }

    private boolean dirty;

    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    public com.google.gson.JsonObject save() {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        known.forEach((u, set) -> {
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            set.forEach(id -> a.add(id.toString()));
            o.add(u.toString(), a);
        });
        return o;
    }

    public void load(com.google.gson.JsonObject o) {
        known.clear();
        o.entrySet().forEach(e -> {
            try {
                Set<ResourceLocation> set = known.computeIfAbsent(UUID.fromString(e.getKey()), k -> new HashSet<>());
                e.getValue().getAsJsonArray().forEach(id -> {
                    ResourceLocation rl = ResourceLocation.tryParse(id.getAsString());
                    if (rl != null) set.add(rl);
                });
            } catch (IllegalArgumentException ignored) {
                // skip a broken player key
            }
        });
    }
}
