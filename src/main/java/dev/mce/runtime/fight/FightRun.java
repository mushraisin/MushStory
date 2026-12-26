package dev.mce.runtime.fight;

import dev.mce.MceServices;
import dev.mce.data.model.Fight;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryWorld;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One fight: who is hit when, the phases, the end. What the character does with the body is in {@link FightMoves}. */
final class FightRun {
    /** Nobody is there for so long: the character rests and is whole again. */
    private static final int ALONE = 100;

    private static final int CHANGE = 45, HIT_AGAIN = 6;
    private static final float OPEN = 1.5f;

    final UUID owner;
    final Fight what;
    final String where;
    final ResourceKey<Level> level;
    Vec3 home;

    private final FightMoves moves = new FightMoves(this);
    private final Set<UUID> seeing = new HashSet<>();
    private NpcEntity npc;
    private ItemStack before = ItemStack.EMPTY;
    private float health;
    private int phase, alone, safe, sought;
    /** The place of the character is known. */
    private boolean met;
    /** The owner has died and not come back yet. */
    private boolean died;

    FightRun(UUID owner, Fight what, String where, ResourceKey<Level> level, Vec3 home) {
        this.owner = owner;
        this.what = what;
        this.where = where;
        this.level = level;
        this.home = home;
        health = what.health();
    }

    String story() {
        return StoryWorld.story(where);
    }

    boolean is(NpcEntity who) {
        return npc == who;
    }

    NpcEntity npc() {
        return npc;
    }

    Fight.Phase phase() {
        return what.phases().get(phase);
    }

    void take(NpcEntity who) {
        npc = who;
        npc.setFighting(true);
        what.item().ifPresent(i -> {
            before = npc.getItemBySlot(EquipmentSlot.MAINHAND);
            npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.get(i)));
        });
        enter(0);
    }

    /** Begins a phase: everything stops for a moment and the character cannot be hurt. */
    private void enter(int to) {
        phase = to;
        moves.stop();
        moves.rest(CHANGE);
        safe = CHANGE;
        npc.playAnimation(ResourceLocation.fromNamespaceAndPath("mce", "boss_roar"), false, 1);
    }

    /** False when the character has fallen. */
    boolean tick(MinecraftServer server) {
        ServerLevel in = server.getLevel(level);
        ServerPlayer p = server.getPlayerList().getPlayer(owner);
        if (in == null || p == null) return true;
        if (p.isDeadOrDying()) died = true;
        else if (died) {
            died = false;
            Actions.run(p, what.lost(), where);
        }
        if (p.level() != in || npc != null && npc.isRemoved()) npc = null;
        if (p.level() == in && npc == null) find(in, p);
        if (npc == null) return true;
        if (health <= 0) return false;
        List<ServerPlayer> near = near(in);
        if (near.stream().anyMatch(n -> MceServices.get().npcs().busy(n.getUUID()))) { // a scene or a talk in between
            npc.getNavigation().stop();
            return true;
        }
        if (near.isEmpty()) {
            if (++alone == ALONE) rest();
            if (alone >= ALONE) moves.back(home);
            else moves.stop();
            return true;
        }
        if (alone >= ALONE) enter(0);
        alone = 0;
        if (safe > 0) safe--;
        if (safe == CHANGE - 12 || npc.tickCount % 20 == 0) near.forEach(this::show);
        if (safe == CHANGE - 12) told(near, p);
        moves.tick(in, near);
        return true;
    }

    /** What a phase begins with, once the character has raised the voice. */
    private void told(List<ServerPlayer> near, ServerPlayer p) {
        npc.level().playSound(null, npc.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2f, 0.8f);
        phase().title()
                .ifPresent(t -> near.forEach(n -> MceNetwork.send(n, new KitPayloads.Title(t, Optional.empty(), 50))));
        Actions.run(p, phase().actions(), where);
    }

    private void find(ServerLevel in, ServerPlayer p) {
        if (!met && p.distanceToSqr(home) < sqr(what.room()) && ++sought == 20) Guests.before(p, what.npc(), 7);
        in
                .getEntitiesOfClass(
                        NpcEntity.class,
                        AABB.ofSize(home, 2 * what.room() + 16, 48, 2 * what.room() + 16),
                        n -> !n.sceneActor()
                                && n.npcId().filter(what.npc()::equals).isPresent())
                .stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(home)))
                .ifPresent(n -> {
                    if (!met) home = n.position();
                    met = true;
                    health = what.health();
                    take(n);
                });
    }

    private void rest() {
        health = what.health();
        phase = 0;
        moves.stop();
        npc.stopAnimation();
        gone();
    }

    private List<ServerPlayer> near(ServerLevel in) {
        return in.players().stream()
                .filter(p -> !p.isSpectator() && !p.isDeadOrDying() && p.distanceToSqr(home) < sqr(what.room()))
                .toList();
    }

    private static double sqr(double a) {
        return a * a;
    }

    // --- hits ---

    boolean hurt(DamageSource by, float amount) {
        boolean friend = by.getEntity() instanceof NpcEntity n && n.companion();
        if (!(by.getEntity() instanceof ServerPlayer) && !friend || safe > 0 || health <= 0) return false;
        if (by.getEntity() instanceof ServerPlayer p && by.getDirectEntity() == p)
            amount *= MceServices.get().progress().defence().back(p, npc);
        boolean open = moves.tired();
        float least = what.next(phase) * what.health(); // no phase is jumped over
        health = Math.max(least, health - amount * (open ? OPEN : 1));
        safe = HIT_AGAIN;
        npc.level().broadcastDamageEvent(npc, by);
        if (health <= least && health > 0) enter(phase + 1);
        send(bar(true));
        return true;
    }

    void stagger() {
        if (health <= 0 || safe > CHANGE - 30) return;
        moves.tire();
        send(bar(true));
    }

    /** Everybody who stands in the zone, but each only once. */
    void strike(Zone zone, float part, float power, List<ServerPlayer> near, Set<UUID> done) {
        for (ServerPlayer p : near) {
            if (done.contains(p.getUUID()) || !zone.hits(p.position(), part)) continue;
            done.add(p.getUUID());
            if (!p.hurt(p.damageSources().mobAttack(npc), what.damage() * power)) continue;
            Vec3 from = zone.shape() == Zone.Shape.DISC ? zone.pos() : npc.position();
            p.knockback(0.6 + power * 0.25, from.x - p.getX(), from.z - p.getZ());
            p.hurtMarked = true;
        }
    }

    // --- what the players see ---

    private FightPayloads.Bar bar(boolean on) {
        List<Float> marks =
                what.phases().stream().skip(1).map(f -> f.below() / 100f).toList();
        Optional<String> name =
                what.name().or(() -> npc.def().map(d -> MceServices.get().npcs().nameKey(owner, what.npc(), d)));
        return new FightPayloads.Bar(npc.getId(), name, health / what.health(), marks, moves.tired(), on, what.look());
    }

    private void show(ServerPlayer p) {
        seeing.add(p.getUUID());
        MceNetwork.send(p, bar(true));
    }

    void send(CustomPacketPayload what) {
        if (!(npc.level() instanceof ServerLevel in)) return;
        for (UUID who : seeing) if (in.getPlayerByUUID(who) instanceof ServerPlayer p) MceNetwork.send(p, what);
    }

    private void gone() {
        send(bar(false));
        send(FightPayloads.Mark.NONE);
        seeing.clear();
    }

    void end() {
        if (npc == null) return;
        moves.stop();
        gone();
        npc.setFighting(false);
        npc.stopAnimation();
        if (what.item().isPresent()) npc.setItemSlot(EquipmentSlot.MAINHAND, before);
    }

    void won(MinecraftServer server) {
        npc.playAnimation(ResourceLocation.fromNamespaceAndPath("mce", "fall"), false, 1);
        npc.level().playSound(null, npc.blockPosition(), SoundEvents.RAVAGER_DEATH, SoundSource.HOSTILE, 1, 0.7f);
        ServerPlayer p = server.getPlayerList().getPlayer(owner);
        if (p != null) Actions.run(p, what.won(), where);
    }

    void effect(Optional<ResourceLocation> own, String usual, Vec3 at, double scale) {
        ResourceLocation id = own.orElse(ResourceLocation.fromNamespaceAndPath("mce", usual));
        if (MceServices.get().effects().exists(id))
            MceServices.get().effects().at((ServerLevel) npc.level(), id, at, npc.getYRot(), 0, scale);
    }
}
