package dev.mce.runtime.dialogue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * One talk for many characters (D281): where it names {@link DialogueNode#THEM}, it is whoever the player has spoken
 * to, so that a whole village answers with the same words.
 */
public final class Them {
    private static final double NEAR = 12;

    private final Map<UUID, ResourceLocation> met = new HashMap<>();
    private final Map<DialogueDef, Boolean> names = new java.util.WeakHashMap<>();

    /** The player speaks to this one now. */
    public void meet(ServerPlayer p, NpcEntity npc) {
        npc.npcId().ifPresent(id -> met.put(p.getUUID(), id));
    }

    public void left(UUID p) {
        met.remove(p);
    }

    private boolean named(DialogueDef d) {
        return names.computeIfAbsent(d, x -> json(x).toString().contains(word(DialogueNode.THEM)));
    }

    private static JsonElement json(DialogueDef d) {
        return DialogueDef.CODEC.encodeStart(JsonOps.INSTANCE, d).getOrThrow();
    }

    private static String word(ResourceLocation id) {
        return '"' + id.toString() + '"';
    }

    /** The talk with the one the player speaks to, or with who stands nearest. */
    DialogueDef of(ServerPlayer p, DialogueDef d) {
        if (!named(d)) return d;
        Optional<ResourceLocation> who = Optional.ofNullable(met.get(p.getUUID())).filter(id -> MceServices.get().npcs().speaker(p, id).isPresent());
        return who.or(() -> near(p)).map(id -> with(d, id)).orElse(d);
    }

    private static DialogueDef with(DialogueDef d, ResourceLocation who) {
        JsonElement now = JsonParser.parseString(json(d).toString().replace(word(DialogueNode.THEM), word(who)));
        return DialogueDef.CODEC.parse(JsonOps.INSTANCE, now).getOrThrow();
    }

    private static Optional<ResourceLocation> near(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(NEAR), n -> n.npcId().isPresent() && n.seenBy(p)).stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(p)))
                .flatMap(NpcEntity::npcId);
    }

    /** For an author who tries it: somebody of the story who has this talk, or of a group, when nobody stands near. */
    public DialogueDef tried(ServerPlayer p, StoryRegistry r, ResourceLocation id, DialogueDef d) {
        if (!named(d)) return d;
        if (near(p).isPresent()) {
            met.remove(p.getUUID());
            return of(p, d);
        }
        Optional<ResourceLocation> who = r.npcs().entrySet().stream()
                .filter(e -> e.getValue().dialogue().filter(id::equals).isPresent())
                .map(Map.Entry::getKey)
                .min(Comparator.naturalOrder())
                .or(() -> r.folks().entrySet().stream()
                        .filter(e -> e.getKey().getNamespace().equals(id.getNamespace()))
                        .flatMap(e -> e.getValue().members().stream())
                        .findFirst())
                .or(() -> r.npcs().keySet().stream().filter(n -> n.getNamespace().equals(id.getNamespace())).min(Comparator.naturalOrder()));
        who.ifPresent(n -> met.put(p.getUUID(), n));
        return who.map(n -> with(d, n)).orElse(d);
    }
}
