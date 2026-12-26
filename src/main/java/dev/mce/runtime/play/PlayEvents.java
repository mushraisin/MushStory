package dev.mce.runtime.play;

import dev.mce.runtime.story.StoryProgress;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

/** What the runs of {@link OwnPart} hear from the game. */
public final class PlayEvents {
    private PlayEvents() {}

    public static void listen(IEventBus bus, StoryProgress progress) {
        GrowDeeds.listen(bus);
        GrowPerks.listen(bus);
        bus.addListener(LivingBreatheEvent.class, e -> {
            if (progress.own("air").of(e.getEntity().getUUID(), "") instanceof AirRun r) r.onBreathe(e);
        });
        bus.addListener(LivingDeathEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p)
                progress.own("loop").each(p.getUUID(), r -> {
                    if (!e.isCanceled()) ((LoopRun) r).onDeath(p, e);
                });
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, LivingDeathEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && progress.own("purse").of(p.getUUID(), "") instanceof PurseRun r) r.onDeath(p);
        });
        bus.addListener(LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && progress.own("wounds").of(p.getUUID(), "") instanceof WoundsRun r)
                r.onHarm(p, e.getSource(), e.getNewDamage());
        });
        bus.addListener(LivingEntityUseItemEvent.Finish.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && progress.own("hunger").of(p.getUUID(), "") instanceof HungerRun r) r.onEaten(p, e.getItem());
        });
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && e.getHand() == InteractionHand.MAIN_HAND
                    && (Hunts.onUse(p, e.getPos()) || GrowRun.onFire(p, e.getPos()))) e.setCanceled(true);
        });
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && (Handlights.onUse(p, e.getHand()) || Lenses.onUse(p, e.getHand()))) e.setCanceled(true);
        });
        bus.addListener(ItemTossEvent.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p) Hunts.onThrown(p, e.getEntity());
        });
        bus.addListener(LivingEvent.LivingVisibilityEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p)
                e.modifyVisibility(Hunts.hidden(p.getUUID()) ? 0 : 1 / (1 + GrowRun.more(p, "quiet")));
        });
        bus.addListener(PlayerWakeUpEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && p.isSleepingLongEnough()
                    && progress.own("wounds").of(p.getUUID(), "") instanceof WoundsRun r) r.onSlept(p);
        });
        bus.addListener(PlayerEvent.StartTracking.class, e -> {
            if (e.getTarget() instanceof ServerPlayer p && e.getEntity() instanceof ServerPlayer by)
                for (String part : OwnParts.SEEN) progress.own(part).each(p.getUUID(), r -> r.seen(p, by));
        });
        bus.addListener(
                EntityMountEvent.class,
                e -> { // nobody falls out of a cart of the story
                    if (e.isDismounting()
                            && !e.getLevel().isClientSide
                            && e.getEntityBeingMounted() instanceof Carrier c
                            && c.holds(e.getEntityMounting())) e.setCanceled(true);
                });
    }
}
