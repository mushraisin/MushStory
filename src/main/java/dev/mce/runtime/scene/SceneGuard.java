package dev.mce.runtime.scene;

import dev.mce.core.config.ServerConfig;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Server side of the input lock (ARCHITECTURE §9 InputLock): players watching a scene cannot
 * use, hit or break things, take no damage, and (by config) cannot chat. The client blocks the
 * keys too; this makes it hold against modified clients.
 */
public final class SceneGuard {
    private final SceneDirector director;
    private final ServerConfig config;

    public SceneGuard(SceneDirector director, ServerConfig config) {
        this.director = director;
        this.config = config;
    }

    public void register(IEventBus bus) {
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> block(e.getEntity(), e));
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> block(e.getEntity(), e));
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, e -> block(e.getEntity(), e));
        bus.addListener(PlayerInteractEvent.EntityInteract.class, e -> block(e.getEntity(), e));
        bus.addListener(PlayerInteractEvent.EntityInteractSpecific.class, e -> block(e.getEntity(), e));
        bus.addListener(AttackEntityEvent.class, e -> block(e.getEntity(), e));
        bus.addListener(LivingIncomingDamageEvent.class, e -> block(e.getEntity(), e));
        bus.addListener(ServerChatEvent.class, e -> {
            if (config.blockChatDuringScenes()) block(e.getPlayer(), e);
        });
    }

    private void block(Entity entity, ICancellableEvent event) {
        if (entity == null || entity.level().isClientSide()) return;
        UUID id = entity.getUUID();
        if (director.watching(id).isPresent()) event.setCanceled(true);
    }
}
