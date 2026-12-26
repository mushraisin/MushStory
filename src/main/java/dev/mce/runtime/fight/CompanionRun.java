package dev.mce.runtime.fight;

import dev.mce.MceServices;
import dev.mce.data.model.Play;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.net.FightPayloads.Order;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.story.Actions;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** One character beside a player (D82): goes along, waits, goes there, fights; falls and gets up again. */
final class CompanionRun {
    private static final int DOWN = 200, SWING = 22, HIT = 9;
    private static final double SEES = 9, SENT = 24, LOST = 26, REACH = 2.6;

    final Play.Companion what;
    final String where;
    Order order = Order.FOLLOW;

    private NpcEntity npc;
    private LivingEntity foe;
    private Vec3 place;
    private float health;
    private ItemStack before = ItemStack.EMPTY;
    private int sought, down, swing, repath, safe, told, calm;

    CompanionRun(Play.Companion what, String where) {
        this.what = what;
        this.where = where;
        health = what.health();
    }

    boolean is(LivingEntity who) {
        return npc == who;
    }

    NpcEntity npc() {
        return npc;
    }

    void tick(ServerPlayer p) {
        if (npc != null && npc.isRemoved()) npc = null;
        if (npc == null && !find(p)) return;
        if (safe > 0) safe--;
        if (++told % 20 == 0) tell(p, true);
        if (down > 0) {
            npc.getNavigation().stop();
            if (--down == 0) up(p);
            return;
        }
        boolean told = npc.directed != null && npc.directed.holds();
        if (npc.talkingTo != null || npc.motion().leading() || told) return;
        if (MceServices.get().npcs().busy(p.getUUID())) {
            npc.getNavigation().stop();
            return;
        }
        if (calm++ > 160 && health < what.health() && calm % 20 == 0) health = Math.min(what.health(), health + 2);
        if (order == Order.FOLLOW && (p.level() != npc.level() || npc.distanceToSqr(p) > LOST * LOST)) {
            if (p.onGround()) beside(p);
            return;
        }
        look(p);
        if (foe != null) fight(p);
        else go(p);
    }

    private boolean find(ServerPlayer p) {
        if (sought++ % 10 != 0) return false;
        Optional<NpcEntity> there = MceServices.get().npcs().find(p, what.npc(), 48);
        if (there.isEmpty() && sought > 40) there = Optional.of(Guests.before(p, what.npc(), 3));
        if (there.isEmpty()) return false;
        npc = there.get();
        MceServices.get().progress().world().leaves(npc);
        npc.setCompanion(true);
        what.item().ifPresent(i -> {
            before = npc.getItemBySlot(EquipmentSlot.MAINHAND);
            npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.get(i)));
        });
        tell(p, true);
        return true;
    }

    /** Too far behind to come on foot. */
    private void beside(ServerPlayer p) {
        Vec3 at =
                p.position().subtract(Vec3.directionFromRotation(0, p.getYRot()).scale(1.5));
        if (!p.serverLevel().noCollision(npc.getType().getSpawnAABB(at.x, at.y, at.z))) at = p.position();
        foe = null;
        npc.getNavigation().stop();
        Vec3 was = npc.position();
        npc.teleportTo(p.serverLevel(), at.x, at.y, at.z, Set.of(), p.getYRot(), 0);
        if (npc.isRemoved()) npc = null; // another one in the other world
        else Reach.moved(npc, was);
    }

    void order(ServerPlayer p, Order o, Vec3 at, LivingEntity whom) {
        if (npc == null || down > 0) return;
        order = o;
        foe = null;
        repath = 0;
        place = o == Order.WAIT ? npc.position() : at;
        if (o == Order.ATTACK) {
            foe = whom;
            order = Order.FOLLOW;
        }
        play("nod", 1.4);
        tell(p, true);
    }

    // --- walks ---

    private void go(ServerPlayer p) {
        if (order == Order.FOLLOW) {
            double far = npc.distanceTo(p);
            npc.getLookControl().setLookAt(p, 12, 30);
            if (far < 2.8) npc.getNavigation().stop();
            else if (far > 4 && --repath <= 0) {
                npc.getNavigation().moveTo(p, far > 8 || p.isSprinting() ? 1.75 : 1.2);
                repath = 8;
            }
            return;
        }
        if (place == null) return;
        if (npc.position().distanceToSqr(place) < 1.4) npc.getNavigation().stop();
        else if (--repath <= 0) {
            npc.getNavigation().moveTo(place.x, place.y, place.z, 1.4);
            repath = 20;
        }
        if (npc.getNavigation().isDone()) npc.getLookControl().setLookAt(p, 8, 30);
    }

    // --- fights ---

    private void look(ServerPlayer p) {
        if (foe != null && (!good(foe) || foe.distanceToSqr(npc) > SENT * SENT)) foe = null;
        if (foe != null || told % 5 != 0 || what.damage() <= 0) return;
        LivingEntity mine = p.getLastHurtMob(), his = p.getLastHurtByMob();
        if (mine != null && good(mine) && p.tickCount - p.getLastHurtMobTimestamp() < 60) foe = mine;
        else if (his != null && good(his)) foe = his;
        else
            foe = npc
                    .level()
                    .getEntitiesOfClass(
                            LivingEntity.class,
                            npc.getBoundingBox().inflate(SEES),
                            e -> good(e) && fights(e) && npc.hasLineOfSight(e))
                    .stream()
                    .min(Comparator.comparingDouble(npc::distanceToSqr))
                    .orElse(null);
        if (foe instanceof Mob m && m.getTarget() == null) m.setTarget(npc);
    }

    private static boolean fights(LivingEntity e) {
        return e instanceof Enemy
                || e instanceof NpcEntity n
                        && MceServices.get().progress().fights().has(n);
    }

    private boolean good(LivingEntity e) {
        return e.isAlive()
                && e != npc
                && e.level() == npc.level()
                && !(e instanceof Player)
                && (!(e instanceof NpcEntity) || fights(e));
    }

    private void fight(ServerPlayer p) {
        calm = 0;
        npc.getLookControl().setLookAt(foe, 30, 30);
        double far = npc.distanceTo(foe) - foe.getBbWidth() / 2;
        if (swing > 0) {
            if (--swing == SWING - HIT && far < REACH + 0.8)
                foe.hurt(npc.damageSources().mobAttack(npc), what.damage());
            return;
        }
        if (far > REACH) {
            if (--repath <= 0) {
                npc.getNavigation().moveTo(foe, 1.5);
                repath = 6;
            }
            return;
        }
        npc.getNavigation().stop();
        npc.setYRot(npc.getYHeadRot());
        play("boss_strike", 2.2); // the blow is at tick 20 of it
        npc.level().playSound(null, npc.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1);
        swing = SWING;
    }

    boolean hurt(DamageSource by, float amount, ServerPlayer p) {
        if (by.getEntity() instanceof Player || down > 0 || safe > 0 || health <= 0) return false;
        calm = 0;
        safe = 10;
        health -= amount;
        npc.level().broadcastDamageEvent(npc, by);
        if (foe == null && by.getEntity() instanceof LivingEntity l && good(l) && what.damage() > 0) foe = l;
        if (health <= 0) {
            health = 0;
            down = DOWN;
            foe = null;
            play("fall", 1);
            for (Mob m : npc.level()
                    .getEntitiesOfClass(Mob.class, npc.getBoundingBox().inflate(16)))
                if (m.getTarget() == npc) m.setTarget(null);
            if (p != null) Actions.run(p, what.lost(), where);
        }
        if (p != null) tell(p, true);
        return true;
    }

    private void up(ServerPlayer p) {
        health = what.health() / 2f;
        safe = 40;
        play("get_up", 1);
        tell(p, true);
    }

    private void play(String anim, double speed) {
        npc.playAnimation(ResourceLocation.fromNamespaceAndPath("mce", anim), false, speed);
    }

    void tell(ServerPlayer p, boolean on) {
        if (npc == null) return;
        Optional<String> name = npc.def().map(d -> MceServices.get().npcs().nameKey(p.getUUID(), what.npc(), d));
        Order now = foe != null ? Order.ATTACK : order;
        MceNetwork.send(
                p,
                new FightPayloads.Beside(
                        npc.getId(), name, health / what.health(), now, down / (float) DOWN, what.orders(), on));
    }

    void end(ServerPlayer p) {
        if (npc == null) return;
        if (p != null) tell(p, false);
        npc.setCompanion(false);
        npc.getNavigation().stop();
        npc.stopAnimation();
        if (what.item().isPresent()) npc.setItemSlot(EquipmentSlot.MAINHAND, before);
        npc.setHome(npc.position());
        Guests.leave(npc);
    }
}
