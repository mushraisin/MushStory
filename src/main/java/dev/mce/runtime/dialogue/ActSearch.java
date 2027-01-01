package dev.mce.runtime.dialogue;

import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Finds the characters of a talk in the world, and does not look for one who is not there again and again. */
final class ActSearch {
    private final Supplier<Optional<ServerPlayer>> player;
    private final Map<ResourceLocation, NpcEntity> found = new HashMap<>();
    private final Map<ResourceLocation, Integer> sought = new HashMap<>();

    ActSearch(Supplier<Optional<ServerPlayer>> player) {
        this.player = player;
    }

    /** @param now even when it was looked for a moment ago */
    NpcEntity look(ResourceLocation id, boolean now, int age) {
        NpcEntity n = found.get(id);
        if (n != null && !n.isRemoved()) return n;
        Integer last = sought.get(id);
        if (!now && last != null && age - last < 10) return null;
        sought.put(id, age);
        n = player.get().flatMap(p -> MceServices.get().npcs().speaker(p, id)).orElse(null);
        found.put(id, n);
        return n;
    }

    void forget(ResourceLocation id) {
        found.remove(id);
        sought.remove(id);
    }

    /** The nearest one with this id around another character. */
    static NpcEntity near(NpcEntity from, String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null) return null;
        return from
                .level()
                .getEntitiesOfClass(
                        NpcEntity.class,
                        from.getBoundingBox().inflate(48),
                        n -> !n.sceneActor() && n.npcId().filter(id::equals).isPresent())
                .stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(from)))
                .orElse(null);
    }
}
