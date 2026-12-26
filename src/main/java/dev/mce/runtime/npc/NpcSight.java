package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.model.NpcDef;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Who can see a character: one player may, while the story of another keeps it hidden (D41). */
final class NpcSight {
    private final NpcEntity npc;
    private boolean choosy; // not everybody saw it a moment ago

    NpcSight(NpcEntity npc) {
        this.npc = npc;
    }

    boolean seenBy(ServerPlayer player) {
        if (npc.sceneActor()
                || npc.pair().filter(p -> p.player() == player.getId()).isPresent()) return true;
        Optional<Expr> when = npc.def().flatMap(NpcDef::seenIf);
        return when.isEmpty()
                || Evaluator.test(when.get(), MceServices.get().npcs().context(player));
    }

    /** The game looks again only when somebody moves; a story changes while they stand. */
    void showAgain(boolean now) {
        if (!now && !choosy) return;
        choosy = now;
        ServerLevel level = (ServerLevel) npc.level();
        var tracked = level.getChunkSource().chunkMap.entityMap.get(npc.getId());
        if (tracked != null) tracked.updatePlayers(level.players());
    }
}
