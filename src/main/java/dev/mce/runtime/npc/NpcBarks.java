package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.NpcDef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    private final Map<UUID, Map<String, Long>> lastBark = new HashMap<>();
    private final Map<UUID, Long> lastAny = new HashMap<>();

    NpcBarks(NpcEntity npc) {
        this.npc = npc;
    }

    void tick(NpcDef def) {
        var folks = MceServices.get().progress().folks();
        boolean own = npc.npcId().filter(id -> !folks.of(id).isEmpty()).isPresent();
        if (own && folks.tells(npc)) return; // there is something more important now
        if (def.barks().isEmpty() && !own || !(npc.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        NpcService service = MceServices.get().npcs();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || service.busy(p.getUUID()) || npc.talkingTo != null) continue;
            if (!npc.seenBy(p)) continue;
            if (now - lastAny.getOrDefault(p.getUUID(), Long.MIN_VALUE / 2) < GLOBAL_GAP) continue;
            Map<String, Long> mine = lastBark.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
            List<Integer> ready = new ArrayList<>();
            List<NpcDef.Bark> all = own ? common(def, folks.lines(p, npc.npcId().get())) : def.barks();
            for (int i = 0; i < all.size(); i++) {
                NpcDef.Bark b = all.get(i);
                if (npc.distanceToSqr(p) > b.range() * b.range()) continue;
                if (now - mine.getOrDefault(b.text(), Long.MIN_VALUE / 2) < b.cooldown()) continue;
                if (b.require().isPresent()
                        && !(Evaluator.eval(b.require().get(), service.context(p)) instanceof Value.Bool(boolean ok)
                                && ok)) continue;
                ready.add(i);
            }
            if (ready.isEmpty()) continue;
            int pick = ready.get(npc.getRandom().nextInt(ready.size()));
            mine.put(all.get(pick).text(), now);
            lastAny.put(p.getUUID(), now);
            service.bark(npc, p, all.get(pick));
        }
        if (lastBark.size() > 64) lastBark.keySet().removeIf(u -> level.getPlayerByUUID(u) == null);
    }

    /** Its own words and those of the folk it belongs to (D281). */
    private static List<NpcDef.Bark> common(NpcDef def, List<String> lines) {
        List<NpcDef.Bark> out = new ArrayList<>(def.barks());
        for (String l : lines) out.add(new NpcDef.Bark(l, Optional.empty(), 900, Optional.empty(), 6));
        return out;
    }
}
