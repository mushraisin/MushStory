package dev.mce.runtime.fight;

import com.google.gson.JsonArray;
import dev.mce.MceServices;
import dev.mce.data.model.Play;
import dev.mce.runtime.net.DuelPayloads;
import dev.mce.runtime.net.DuelPayloads.Side;
import dev.mce.runtime.net.DuelPayloads.Step;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryPart;
import dev.mce.runtime.story.StoryWorld;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * A duel (D83): both wait, the blow comes slowly from one side, the player answers on that side in time or is hit.
 * It is short, so it is not saved: after a restart whoever asked for it asks again.
 */
public final class Duels implements StoryPart {
    private static final double APART = 2.9;
    private static final int READY = 60, AFTER = 30, END = 50, FASTEST = 8, LATE = 4;
    /** Our blows land at this tick of their animation. */
    private static final int BLOW = 20;

    private static final class Run {
        final Play.Duel what;
        final String where;
        NpcEntity npc;
        ItemStack before = ItemStack.EMPTY;
        Vec3 at;
        Step step = Step.READY;
        Side side = Side.UP;
        int left = READY, length = READY, round, mine, foes;
        boolean answered, right;

        Run(Play.Duel what, String where) {
            this.what = what;
            this.where = where;
            mine = what.lives();
            foes = what.foe();
        }
    }

    private final Map<UUID, Run> all = new HashMap<>();

    public void start(ServerPlayer p, Play.Duel d, String where) {
        stop(p);
        all.put(p.getUUID(), new Run(d, where));
    }

    public boolean duels(UUID who) {
        return all.containsKey(who);
    }

    private void stop(ServerPlayer p) {
        Run r = all.remove(p.getUUID());
        if (r == null || r.npc == null) return;
        send(p, r, false);
        MceServices.get().animations().stop(p);
        r.npc.setFighting(false);
        r.npc.stopAnimation();
        if (r.what.item().isPresent()) r.npc.setItemSlot(EquipmentSlot.MAINHAND, r.before);
        r.npc.setHome(r.npc.position());
        Guests.leave(r.npc);
    }

    @Override
    public void tick(MinecraftServer server) {
        for (UUID who : List.copyOf(all.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(who);
            Run r = all.get(who);
            if (r == null) continue;
            if (p == null) {
                if (r.npc != null) r.npc.setFighting(false);
                all.remove(who);
            } else if (p.isDeadOrDying() || r.npc != null && (r.npc.isRemoved() || r.npc.level() != p.level())) stop(p);
            else if (!MceServices.get().npcs().busy(who)) step(p, r);
        }
    }

    private void step(ServerPlayer p, Run r) {
        if (r.npc == null) {
            if (!p.onGround() && !p.getAbilities().flying) return;
            begin(p, r);
            return;
        }
        if (p.position().distanceToSqr(r.at) > 0.5) p.teleportTo(r.at.x, r.at.y, r.at.z);
        if (--r.left > (r.step == Step.BLOW && !r.answered ? -LATE : 0)) return;
        switch (r.step) {
            case READY, AFTER -> {
                if (r.mine <= 0 || r.foes <= 0) {
                    last(p, r);
                    return;
                }
                r.answered = false;
                play(r.npc, "duel_stand", true, 1);
                MceServices.get().animations().play(p, id("guard"), true, 1);
                next(p, r, Step.WAIT, 24 + p.getRandom().nextInt(44));
            }
            case WAIT -> {
                if (!r.answered) { // the same side twice in a row is rare
                    Side s = Side.values()[p.getRandom().nextInt(3)];
                    r.side = s == r.side ? Side.values()[p.getRandom().nextInt(3)] : s;
                }
                int time = Math.max(FASTEST, r.what.time() - r.round);
                r.round++;
                play(r.npc, "duel_" + name(r.side), false, (double) BLOW / time);
                next(p, r, Step.BLOW, time);
            }
            case BLOW -> result(p, r);
            case WON, LOST -> {
                boolean won = r.step == Step.WON;
                stop(p);
                Actions.run(p, won ? r.what.won() : r.what.lost(), r.where);
            }
        }
    }

    private void begin(ServerPlayer p, Run r) {
        ResourceLocation id = r.what.npc();
        Vec3 there = Guests.place(p, APART);
        r.npc = MceServices.get()
                .npcs()
                .find(p, id, 48)
                .orElseGet(() -> Guests.at(p.serverLevel(), id, there, p.getYRot() + 180));
        MceServices.get().progress().world().leaves(r.npc);
        r.npc.motion().cancelLead();
        r.npc.setFighting(true);
        float yaw = p.getYRot() + 180;
        r.npc.moveTo(there.x, there.y, there.z, yaw, 0);
        r.npc.setYBodyRot(yaw);
        r.npc.setYHeadRot(yaw);
        r.npc.setDeltaMovement(Vec3.ZERO);
        r.at = p.position();
        r.what.item().ifPresent(i -> {
            r.before = r.npc.getItemBySlot(EquipmentSlot.MAINHAND);
            r.npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.get(i)));
        });
        play(r.npc, "duel_stand", true, 1);
        MceServices.get().animations().play(p, id("guard"), true, 1);
        next(p, r, Step.READY, READY);
    }

    private void next(ServerPlayer p, Run r, Step step, int ticks) {
        r.step = step;
        r.left = r.length = ticks;
        send(p, r, true);
    }

    private void send(ServerPlayer p, Run r, boolean on) {
        var name = r.npc.def().map(d -> MceServices.get().npcs().nameKey(p.getUUID(), r.what.npc(), d));
        MceNetwork.send(
                p,
                new DuelPayloads.State(
                        on,
                        r.npc.getId(),
                        name,
                        r.step,
                        r.length,
                        r.side,
                        r.mine,
                        r.foes,
                        r.what.lives(),
                        r.what.foe(),
                        r.right,
                        r.what.look()));
    }

    public void onAnswer(ServerPlayer p, DuelPayloads.Answer a) {
        Run r = all.get(p.getUUID());
        if (r == null || r.npc == null || r.answered || r.step != Step.WAIT && r.step != Step.BLOW) return;
        r.answered = true;
        r.right = r.step == Step.BLOW && a.side() == r.side;
        if (r.step == Step.WAIT) { // too early: the other one uses it at once
            r.left = 1;
            r.side = a.side() == Side.UP ? Side.LEFT : Side.UP;
        }
    }

    private void result(ServerPlayer p, Run r) {
        if (!r.answered) r.right = false;
        Vec3 mid = p.getEyePosition().add(r.npc.getEyePosition()).scale(0.5);
        if (r.right) {
            r.foes--;
            MceServices.get().animations().play(p, id("duel_answer"), false, 0.8);
            play(r.npc, "stagger", false, 0.8);
            sound(p, SoundEvents.SHIELD_BLOCK, 1.4f);
            sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 0.7f);
            p.serverLevel().sendParticles(ParticleTypes.CRIT, mid.x, mid.y - 0.2, mid.z, 16, 0.1, 0.1, 0.1, 0.4);
        } else {
            r.mine--;
            MceServices.get().animations().play(p, id("stagger"), false, 0.8);
            sound(p, SoundEvents.PLAYER_ATTACK_STRONG, 0.7f);
            sound(p, SoundEvents.PLAYER_HURT, 0.9f);
        }
        next(p, r, Step.AFTER, AFTER);
    }

    private void last(ServerPlayer p, Run r) {
        boolean won = r.foes <= 0;
        if (won) play(r.npc, "fall", false, 0.7);
        else MceServices.get().animations().play(p, id("fall"), false, 0.7);
        next(p, r, won ? Step.WON : Step.LOST, END);
    }

    private static ResourceLocation id(String anim) {
        return ResourceLocation.fromNamespaceAndPath("mce", anim);
    }

    private static String name(Side s) {
        return s.name().toLowerCase(Locale.ROOT);
    }

    private static void play(NpcEntity npc, String anim, boolean loop, double speed) {
        npc.playAnimation(id(anim), loop, speed);
    }

    private static void sound(ServerPlayer p, SoundEvent s, float pitch) {
        p.level().playSound(null, p.getX(), p.getY() + 1, p.getZ(), s, SoundSource.PLAYERS, 1, pitch);
    }

    /** Nothing else hurts the one who duels. */
    public void onDamage(LivingIncomingDamageEvent e) {
        if (all.containsKey(e.getEntity().getUUID())) e.setCanceled(true);
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        Run r = all.get(p.getUUID());
        if (r != null && StoryWorld.story(r.where).equals(story)) stop(p);
    }

    @Override
    public void clear() {
        all.clear();
    }

    @Override
    public boolean takeDirty() {
        return false;
    }

    @Override
    public JsonArray save() {
        return new JsonArray();
    }

    @Override
    public void load(JsonArray from) {}
}
