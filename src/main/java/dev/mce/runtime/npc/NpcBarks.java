package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.NpcDef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Short lines an NPC says to players passing by, shown as a speech bubble over its head (D12).
 * Per player and per bark cooldowns; nothing while the player is busy with a dialogue or scene.
 */
final class NpcBarks {
    /** Minimum gap between any two barks of one NPC to one player. */
    private static final int GLOBAL_GAP = 100;

    private final NpcEntity npc;
    private final Map<UUID, Map<Integer, Long>> lastBark = new HashMap<>();
    private final Map<UUID, Long> lastAny = new HashMap<>();

    NpcBarks(NpcEntity npc) {
        this.npc = npc;
    }

    void tick(NpcDef def) {
        if (def.barks().isEmpty() || !(npc.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        NpcService service = MceServices.get().npcs();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || service.busy(p.getUUID()) || npc.talkingTo != null) continue;
            if (!npc.seenBy(p)) continue;
            if (now - lastAny.getOrDefault(p.getUUID(), Long.MIN_VALUE / 2) < GLOBAL_GAP) continue;
            Map<Integer, Long> mine = lastBark.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
            List<Integer> ready = new ArrayList<>();
            for (int i = 0; i < def.barks().size(); i++) {
                NpcDef.Bark b = def.barks().get(i);
                if (npc.distanceToSqr(p) > b.range() * b.range()) continue;
                if (now - mine.getOrDefault(i, Long.MIN_VALUE / 2) < b.cooldown()) continue;
                if (b.require().isPresent()
                        && !(Evaluator.eval(b.require().get(), service.context(p)) instanceof Value.Bool(boolean ok)
                                && ok)) continue;
                ready.add(i);
            }
            if (ready.isEmpty()) continue;
            int pick = ready.get(npc.getRandom().nextInt(ready.size()));
            mine.put(pick, now);
            lastAny.put(p.getUUID(), now);
            service.bark(npc, p, def.barks().get(pick));
        }
        if (lastBark.size() > 64) lastBark.keySet().removeIf(u -> level.getPlayerByUUID(u) == null);
    }
}
