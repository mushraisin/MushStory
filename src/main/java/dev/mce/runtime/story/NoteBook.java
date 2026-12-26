package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.NoteDef;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Which notes each player has found (D42). Saved with the story; the journal shows them. */
public final class NoteBook {
    private final Supplier<StoryRegistry> registry;
    /** In the order they were found. */
    private final Map<UUID, Set<ResourceLocation>> found = new HashMap<>();

    private boolean dirty;

    public NoteBook(Supplier<StoryRegistry> registry) {
        this.registry = registry;
    }

    public boolean has(UUID player, ResourceLocation note) {
        return found.getOrDefault(player, Set.of()).contains(note);
    }

    /**
     * Gives a note, or opens one the player already has.
     *
     * @return false when there is no such note in the story
     */
    public boolean give(ServerPlayer p, ResourceLocation id, boolean open) {
        if (!registry.get().notes().containsKey(id)) return false;
        boolean added =
                found.computeIfAbsent(p.getUUID(), k -> new LinkedHashSet<>()).add(id);
        dirty |= added;
        if (added || open) send(p, Optional.of(id.toString()), open);
        return true;
    }

    public boolean take(ServerPlayer p, ResourceLocation id) {
        Set<ResourceLocation> mine = found.get(p.getUUID());
        if (mine == null || !mine.remove(id)) return false;
        dirty = true;
        send(p, Optional.empty(), false);
        return true;
    }

    /** Sends the whole journal of notes; one deleted from the story is left out but not forgotten. */
    private void send(ServerPlayer p, Optional<String> fresh, boolean open) {
        List<KitPayloads.Note> all = new ArrayList<>();
        for (ResourceLocation id : found.getOrDefault(p.getUUID(), Set.of())) {
            NoteDef n = registry.get().notes().get(id);
            if (n != null) all.add(KitPayloads.Note.of(id, n));
        }
        MceNetwork.send(p, new KitPayloads.Notes(all, fresh, open));
    }

    public void onLogin(ServerPlayer p) {
        send(p, Optional.empty(), false);
    }

    /** The texts or the look may be different now. */
    public void onRebuild(MinecraftServer server, StoryRegistry ignored) {
        server.getPlayerList().getPlayers().forEach(this::onLogin);
    }

    public void clear() {
        found.clear();
    }

    // --- save ---

    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    public JsonObject save() {
        JsonObject o = new JsonObject();
        found.forEach((u, set) -> {
            JsonArray a = new JsonArray();
            set.forEach(id -> a.add(id.toString()));
            o.add(u.toString(), a);
        });
        return o;
    }

    public void load(JsonObject o) {
        found.clear();
        o.entrySet().forEach(e -> {
            Set<ResourceLocation> set = new LinkedHashSet<>();
            e.getValue().getAsJsonArray().forEach(id -> {
                ResourceLocation rl = ResourceLocation.tryParse(id.getAsString());
                if (rl != null) set.add(rl);
            });
            try {
                found.put(UUID.fromString(e.getKey()), set);
            } catch (IllegalArgumentException ignored) {
                // a broken player key costs only that player's list
            }
        });
    }
}
