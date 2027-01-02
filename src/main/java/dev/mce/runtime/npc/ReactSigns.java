package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.Handing;
import dev.mce.data.model.React;
import dev.mce.data.model.React.On;
import dev.mce.runtime.play.Handlights;
import dev.mce.runtime.play.Hunts;
import dev.mce.runtime.play.WoundsRun;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** What a character can notice about a player (D119). */
public final class ReactSigns {
    /** So hurt that it is seen without the wounds of the story. */
    private static final float WEAK = 0.4f;

    private ReactSigns() {}

    public static boolean met(NpcEntity npc, ServerPlayer p, React r) {
        double far = npc.distanceTo(p);
        if (far > r.reach()) return false;
        boolean is = switch (r.to()) {
            case WEAPON -> weapon(p.getMainHandItem(), r);
            case AIM -> weapon(p.getMainHandItem(), r) && looksAt(p, npc, npc.getBbHeight() * 0.6, 0.6);
            case HOLDS -> holds(p, r);
            case WEARS -> wears(p, r);
            case WOUND -> p.getHealth() < p.getMaxHealth() * WEAK || WoundsRun.hurt(p);
            case STARE -> looksAt(p, npc, npc.getEyeHeight(), 0.4);
            case LIGHT -> Handlights.falls(p, npc.getEyePosition());
            case SNEAK -> p.isCrouching();
            case BUMP -> bumps(npc, p);
            case NEAR, HIT, STEALS, BREAKS, KILLS, HELPS -> true;
            case GIFT -> false; // it is given, not noticed
        };
        if (!is) return false;
        return switch (r.to()) {
            case BUMP, HIT -> true; // felt, not seen
            default -> sees(npc, p, far);
        };
    }

    private static boolean weapon(ItemStack s, React r) {
        if (r.item().isPresent()) return Handing.is(r.item().get(), s);
        return s.is(Tags.Items.MELEE_WEAPON_TOOLS) || s.is(Tags.Items.RANGED_WEAPON_TOOLS);
    }

    private static boolean holds(ServerPlayer p, React r) {
        for (ItemStack s : p.getHandSlots())
            if (r.item().isPresent() ? Handing.is(r.item().get(), s) : !s.isEmpty()) return true;
        return false;
    }

    /** Without an item: something over the face. */
    private static boolean wears(ServerPlayer p, React r) {
        if (r.item().isEmpty()) return !p.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        for (ItemStack s : p.getArmorSlots()) if (Handing.is(r.item().get(), s)) return true;
        return false;
    }

    private static boolean looksAt(ServerPlayer p, NpcEntity npc, double height, double wide) {
        Vec3 to = npc.position().add(0, height, 0).subtract(p.getEyePosition());
        double along = to.dot(p.getLookAngle());
        return along > 0 && to.subtract(p.getLookAngle().scale(along)).length() < wide;
    }

    /** Runs or walks into them; standing close is not enough. */
    private static boolean bumps(NpcEntity npc, ServerPlayer p) {
        Vec3 step = p.getKnownMovement().multiply(1, 0, 1);
        return step.length() > 0.05
                && step.dot(npc.position().subtract(p.position())) > 0
                && p.getBoundingBox().inflate(0.12, 0, 0.12).intersects(npc.getBoundingBox());
    }

    private static boolean sees(NpcEntity npc, ServerPlayer p, double far) {
        if (p.isInvisible() || Hunts.hidden(p.getUUID())) return false;
        Vec3 way = p.position().subtract(npc.position());
        double turned = Math.toDegrees(Math.atan2(-way.x, way.z)) - npc.getYHeadRot();
        return (far < 1.5 || Math.abs(Mth.wrapDegrees(turned)) < 100) && npc.hasLineOfSight(p);
    }

    /** @param about whom it was done to, or null */
    private static void happens(ServerPlayer p, On what, Entity about) {
        for (NpcEntity n : p.serverLevel()
                .getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(24)))
            if (!n.sceneActor()) n.reacts.happens(what, p);
        MceServices.get().progress().folks().seen(p, what, about instanceof NpcEntity n ? n : null, p.getMainHandItem());
    }

    /** What happens in a moment is heard from the game. */
    public static void listen(IEventBus bus) {
        bus.addListener(AttackEntityEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getTarget() instanceof NpcEntity n)) return;
            n.reacts.happens(On.HIT, p);
            MceServices.get().progress().folks().seen(p, On.HIT, n, p.getMainHandItem());
        });
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p
                    && !p.isSecondaryUseActive()
                    && e.getLevel().getBlockEntity(e.getPos()) instanceof Container) happens(p, On.STEALS, null);
        });
        bus.addListener(BlockEvent.BreakEvent.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p) happens(p, On.BREAKS, null);
        });
        bus.addListener(LivingDeathEvent.class, e -> {
            if (e.getSource().getEntity() instanceof ServerPlayer p && p != e.getEntity())
                happens(p, e.getEntity() instanceof Enemy ? On.HELPS : On.KILLS, e.getEntity());
        });
    }
}
