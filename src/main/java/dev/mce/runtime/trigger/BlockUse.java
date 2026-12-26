package dev.mce.runtime.trigger;

import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Triggers with {@code when: use} (D42): a right click on a block in their shape. What the block does
 * by itself is left out, so a lectern does not open over a note. A hint shows while the player looks.
 */
public final class BlockUse {
    private static final int PERIOD = 4;

    private final TriggerService triggers;
    private final Map<UUID, Optional<String>> shown = new HashMap<>();

    public BlockUse(TriggerService triggers) {
        this.triggers = triggers;
    }

    public void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        if (e.isCanceled() || e.getHand() != InteractionHand.MAIN_HAND) return;
        triggers.usable(p, e.getPos().getCenter()).ifPresent(t -> {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            triggers.tryFire(p, t.getKey(), t.getValue(), p.server.overworld().getGameTime());
        });
    }

    public void tick(MinecraftServer server) {
        if (server.getTickCount() % PERIOD != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Optional<String> now = prompt(p);
            if (now.equals(shown.getOrDefault(p.getUUID(), Optional.empty()))) continue;
            shown.put(p.getUUID(), now);
            MceNetwork.send(p, new KitPayloads.Prompt(now));
        }
    }

    private Optional<String> prompt(ServerPlayer p) {
        if (p.isSpectator()) return Optional.empty();
        HitResult hit = p.pick(p.blockInteractionRange(), 1, false);
        if (!(hit instanceof BlockHitResult b) || hit.getType() == HitResult.Type.MISS) return Optional.empty();
        return triggers.usable(p, b.getBlockPos().getCenter())
                .flatMap(t -> t.getValue().prompt());
    }

    public void forget(ServerPlayer p) {
        shown.remove(p.getUUID());
    }
}
