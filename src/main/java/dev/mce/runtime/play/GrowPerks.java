package dev.mce.runtime.play;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** Gifts of skills that are no attribute of the game (D130). */
final class GrowPerks {
    /** Ticks until death can be turned away again, for one of this gift. */
    private static final int AGAIN = 20 * 60 * 20;

    private GrowPerks() {}

    static void listen(IEventBus bus) {
        bus.addListener(LivingIncomingDamageEvent.class, GrowPerks::hurt);
        bus.addListener(EventPriority.LOW, LivingDeathEvent.class, GrowPerks::death);
        bus.addListener(CriticalHitEvent.class, e -> {
            if (e.isCriticalHit() || !chance(e.getEntity(), "crit")) return;
            e.setCriticalHit(true);
            e.setDamageMultiplier(1.5f);
        });
        bus.addListener(PlayerXpEvent.XpChange.class, e -> {
            if (e.getAmount() <= 0 || !(e.getEntity() instanceof ServerPlayer p)) return;
            double more = e.getAmount() * GrowRun.more(p, "learn");
            e.setAmount(e.getAmount() + (int) Math.floor(more + p.getRandom().nextDouble()));
        });
        bus.addListener(EventPriority.LOW, BlockDropsEvent.class, GrowPerks::drops);
    }

    private static boolean chance(Object who, String what) {
        return who instanceof ServerPlayer p && p.getRandom().nextDouble() < GrowRun.more(p, what);
    }

    private static void hurt(LivingIncomingDamageEvent e) {
        var by = e.getSource();
        if (e.getEntity() instanceof ServerPlayer p
                && (by.is(DamageTypeTags.IS_FIRE)
                        || by.is(DamageTypeTags.IS_EXPLOSION)
                        || by.is(DamageTypeTags.WITCH_RESISTANT_TO)))
            e.setAmount((float) (e.getAmount() * (1 - Math.min(0.8, GrowRun.more(p, "ward")))));
        if (!(by.getEntity() instanceof ServerPlayer p) || p == e.getEntity()) return;
        double more = by.getDirectEntity() instanceof Projectile ? GrowRun.more(p, "arrow") : 0;
        if (p.getHealth() <= p.getMaxHealth() / 3) more += GrowRun.more(p, "rage");
        if (behind(e.getEntity(), p)) more += GrowRun.more(p, "back");
        if (more > 0) e.setAmount((float) (e.getAmount() * (1 + more)));
    }

    private static boolean behind(LivingEntity who, LivingEntity by) {
        Vec3 to = by.position().subtract(who.position()).multiply(1, 0, 1);
        double turn = Math.toRadians(who.yBodyRot);
        return to.lengthSqr() > 0.01 && to.normalize().dot(new Vec3(-Math.sin(turn), 0, Math.cos(turn))) < -0.4;
    }

    private static void death(LivingDeathEvent e) {
        if (e.isCanceled()) return;
        if (e.getSource().getEntity() instanceof ServerPlayer by && by != e.getEntity()) {
            double takes = GrowRun.many(by, "leech");
            if (takes > 0) by.heal((float) takes);
        }
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            return;
        double second = GrowRun.many(p, "second");
        if (second <= 0) return;
        GrowRun r = GrowRun.of(p.getUUID()).orElseThrow();
        if (!r.rested((int) (AGAIN / Math.max(0.1, second)))) return;
        e.setCanceled(true);
        p.setHealth(Math.min(6, p.getMaxHealth()));
        p.invulnerableTime = 40;
        p.clearFire();
        p.level()
                .playSound(
                        null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
        r.news(p, "second");
    }

    /** A second time the same from ore and ripe crops, but never the block itself. */
    private static void drops(BlockDropsEvent e) {
        if (!(e.getBreaker() instanceof ServerPlayer p)
                || !e.getState().is(Tags.Blocks.ORES) && !GrowDeeds.ripe(e.getState())
                || !chance(p, "yield")) return;
        for (ItemEntity i : List.copyOf(e.getDrops())) {
            if (i.getItem().getItem() instanceof BlockItem b
                    && b.getBlock() == e.getState().getBlock()) continue;
            ItemEntity more = new ItemEntity(
                    e.getLevel(), i.getX(), i.getY(), i.getZ(), i.getItem().copy());
            more.setDefaultPickUpDelay();
            e.getDrops().add(more);
        }
    }
}
