package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Ground;
import dev.mce.runtime.npc.NpcEntity;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** What the game asks before something happens at a place that has rules (D181). */
public final class Zones {
    private Zones() {}

    public static void listen(IEventBus bus) {
        bus.addListener(EventPriority.HIGH, BlockEvent.BreakEvent.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p && stops(p, e.getPos(), z -> !z.breaks(), "break")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGH, BlockEvent.EntityPlaceEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && stops(p, e.getPos(), z -> !z.builds(), "build")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.LOW, PlayerInteractEvent.RightClickBlock.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || e.isCanceled()) return; // the story has taken the click
            BlockState s = p.level().getBlockState(e.getPos());
            if (works(s, p.serverLevel(), e.getPos()) && stops(p, e.getPos(), z -> !z.uses(), "use"))
                e.setUseBlock(TriState.FALSE);
            if (puts(e.getItemStack())
                    && stops(p, e.getPos().relative(e.getFace() == null ? net.minecraft.core.Direction.UP : e.getFace()), z -> !z.builds(), "build"))
                e.setUseItem(TriState.FALSE);
        });
        bus.addListener(EventPriority.HIGH, AttackEntityEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && e.getTarget() instanceof LivingEntity
                    && stops(p, e.getTarget().position(), z -> !z.fights(), "fight")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, Zones::hurt);
        bus.addListener(FinalizeSpawnEvent.class, e -> {
            if (e.getSpawnType() != MobSpawnType.COMMAND
                    && monster(e.getEntity())
                    && ruled(e.getEntity().level(), new Vec3(e.getX(), e.getY(), e.getZ()), z -> !z.monsters()))
                e.setSpawnCancelled(true);
        });
        bus.addListener(ExplosionEvent.Detonate.class, e -> e.getAffectedBlocks()
                .removeIf(b -> ruled(e.getLevel(), b.getCenter(), z -> !z.breaks())));
        bus.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> {
            if (!e.isEndConquered() && e.getEntity() instanceof ServerPlayer p)
                MceServices.get().progress().own("revive").each(p.getUUID(), r -> ((ReviveRun) r).back(p));
        });
    }

    private static void hurt(LivingIncomingDamageEvent e) {
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        boolean fight = e.getSource().getEntity() instanceof LivingEntity;
        if (e.getEntity() instanceof ServerPlayer p
                && rule(p, p.position(), z -> !z.harm() || fight && !z.fights()) != null) e.setCanceled(true);
        else if (e.getSource().getEntity() instanceof ServerPlayer p
                && e.getEntity() != p
                && stops(p, e.getEntity().position(), z -> !z.fights(), "fight")) e.setCanceled(true);
    }

    /** Whoever builds the story is not held by its rules. */
    static boolean free(ServerPlayer p) {
        return p.gameMode.isCreative() || p.isSpectator();
    }

    /** One the game sends by itself, not one of the story. */
    static boolean monster(Mob m) {
        return m instanceof Enemy && !(m instanceof NpcEntity) && !m.hasCustomName() && !m.isPersistenceRequired();
    }

    /** A block that does something when it is clicked; those of the mod belong to the story. */
    public static boolean works(BlockState s, Level l, BlockPos at) {
        var b = s.getBlock();
        if (BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("mce")) return false;
        return s.getMenuProvider(l, at) != null
                || b instanceof DoorBlock
                || b instanceof TrapDoorBlock
                || b instanceof FenceGateBlock
                || b instanceof LeverBlock
                || b instanceof ButtonBlock;
    }

    /** With this a block appears in the world. */
    public static boolean puts(ItemStack s) {
        return s.getItem() instanceof BlockItem
                || s.getItem() instanceof BucketItem
                || s.getItem() instanceof FlintAndSteelItem
                || s.getItem() instanceof FireChargeItem;
    }

    private static boolean stops(ServerPlayer p, BlockPos at, Predicate<Ground.Zone> which, String rule) {
        return stops(p, at.getCenter(), which, rule);
    }

    private static boolean stops(ServerPlayer p, Vec3 at, Predicate<Ground.Zone> which, String rule) {
        ZoneRun r = rule(p, at, which);
        if (r != null) r.say(p, rule);
        return r != null;
    }

    private static ZoneRun rule(ServerPlayer p, Vec3 at, Predicate<Ground.Zone> which) {
        if (free(p)) return null;
        ZoneRun[] out = new ZoneRun[1];
        MceServices.get().progress().own("zone").each(p.getUUID(), r -> {
            if (r instanceof ZoneRun z && which.test(z.what()) && z.at(p.level(), at)) out[0] = z;
        });
        return out[0];
    }

    /** For any player who is here now. */
    private static boolean ruled(Level l, Vec3 at, Predicate<Ground.Zone> which) {
        return MceServices.get()
                .progress()
                .own("zone")
                .like(r -> r.told != null && r instanceof ZoneRun z && which.test(z.what()) && z.at(l, at))
                .isPresent();
    }

    /** For the client: whether this player is held by no rules. */
    public static boolean free(Player p, boolean creative) {
        return creative || p.isSpectator();
    }
}
