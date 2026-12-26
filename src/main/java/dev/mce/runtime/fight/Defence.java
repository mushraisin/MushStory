package dev.mce.runtime.fight;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Play;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.StoryPart;
import dev.mce.runtime.story.StoryWorld;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** What a player has learned to do in a fight (D81): to dodge, to block, to strike back after a block in time. */
public final class Defence implements StoryPart {
    /** How long nothing hits who dodges; how soon they can again. */
    private static final int DODGE = 9, AGAIN = 15;
    /** A block begun so late is one in time; so long after it a hit is a strong one. */
    private static final int IN_TIME = 7, BACK = 34;

    private static final float LEFT = 0.3f;

    private static final class Item {
        boolean dodge, block, guards;
        float power;
        String where;
        int guard, safe, again, back;
    }

    private final Map<UUID, Item> all = new HashMap<>();
    private boolean dirty;

    public void set(ServerPlayer p, Play.Skills s, String where) {
        dirty = true;
        if (!s.dodge() && !s.block()) {
            all.remove(p.getUUID());
        } else {
            Item i = all.computeIfAbsent(p.getUUID(), id -> new Item());
            i.dodge = s.dodge();
            i.block = s.block();
            i.power = (float) s.power();
            i.where = where;
        }
        tell(p, true);
    }

    /** @param news the player is told which keys do it */
    private void tell(ServerPlayer p, boolean news) {
        Item i = all.get(p.getUUID());
        MceNetwork.send(p, new FightPayloads.Skills(i != null && i.dodge, i != null && i.block, news));
    }

    public void onLogin(ServerPlayer p) {
        if (all.containsKey(p.getUUID())) tell(p, false);
    }

    private static boolean free(ServerPlayer p) {
        return !p.isDeadOrDying()
                && !p.isSpectator()
                && !MceServices.get().npcs().busy(p.getUUID());
    }

    public void onDodge(ServerPlayer p, FightPayloads.Dodge d) {
        Item i = all.get(p.getUUID());
        if (i == null || !i.dodge || i.again > 0 || !free(p)) return;
        i.safe = DODGE;
        i.again = AGAIN;
        i.guards = false;
        play(p, "dodge_" + d.way().name().toLowerCase(java.util.Locale.ROOT), false);
        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 1.7f);
        p.serverLevel().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 5, 0.2, 0, 0.2, 0.02);
    }

    public void onGuard(ServerPlayer p, FightPayloads.Guard g) {
        Item i = all.get(p.getUUID());
        if (i == null || !i.block || i.guards == g.on() || g.on() && !free(p)) return;
        i.guards = g.on();
        // letting go and pressing again and again is not in time
        i.guard = i.guard > 0 && i.guard < 12 && g.on() ? IN_TIME + 1 : 0;
        if (g.on()) play(p, "guard", true);
        else MceServices.get().animations().stop(p);
    }

    private static void play(ServerPlayer p, String anim, boolean loop) {
        MceServices.get().animations().play(p, ResourceLocation.fromNamespaceAndPath("mce", anim), loop, 1);
    }

    private static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY() + 1, p.getZ(), s, SoundSource.PLAYERS, volume, pitch);
    }

    public void onDamage(LivingIncomingDamageEvent e) {
        DamageSource by = e.getSource();
        if (e.getEntity() instanceof ServerPlayer p) {
            hit(p, e, by);
        } else if (by.getEntity() instanceof ServerPlayer p && by.getDirectEntity() == p) {
            e.setAmount(e.getAmount() * back(p, e.getEntity()));
        }
    }

    private void hit(ServerPlayer p, LivingIncomingDamageEvent e, DamageSource by) {
        Item i = all.get(p.getUUID());
        Entity from = by.getDirectEntity() != null ? by.getDirectEntity() : by.getEntity();
        if (i == null || from == null || by.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (i.safe > 0) {
            e.setCanceled(true);
            return;
        }
        if (!i.guards || !before(p, from)) return;
        if (i.guard > IN_TIME) {
            e.setAmount(e.getAmount() * LEFT);
            sound(p, SoundEvents.SHIELD_BLOCK, 0.8f, 0.9f);
            MceNetwork.send(p, new FightPayloads.Blocked(false));
            return;
        }
        e.setCanceled(true);
        i.back = BACK;
        sound(p, SoundEvents.SHIELD_BLOCK, 1, 1.5f);
        sound(p, SoundEvents.TRIDENT_HIT, 0.9f, 1.3f);
        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(1.7));
        p.serverLevel().sendParticles(ParticleTypes.CRIT, at.x, at.y - 0.2, at.z, 10, 0.1, 0.1, 0.1, 0.35);
        MceNetwork.send(p, new FightPayloads.Blocked(true));
        if (by.getEntity() instanceof NpcEntity n)
            MceServices.get().progress().fights().stagger(n);
        if (by.getEntity() instanceof LivingEntity l && l.distanceToSqr(p) < 36)
            l.knockback(0.7, p.getX() - l.getX(), p.getZ() - l.getZ());
    }

    /** What the player blocks is before them. */
    private static boolean before(ServerPlayer p, Entity from) {
        Vec3 way = from.position().subtract(p.position());
        if (way.horizontalDistanceSqr() < 0.3) return true;
        float yaw = (float) Math.toDegrees(Mth.atan2(-way.x, way.z));
        return Math.abs(Mth.wrapDegrees(yaw - p.getYRot())) < 80;
    }

    /** How much stronger this hit is: the first one after a block in time. */
    float back(ServerPlayer p, Entity whom) {
        Item i = all.get(p.getUUID());
        if (i == null || i.back <= 0) return 1;
        i.back = 0;
        sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.8f);
        p.serverLevel()
                .sendParticles(
                        ParticleTypes.ENCHANTED_HIT,
                        whom.getX(),
                        whom.getEyeY() - 0.4,
                        whom.getZ(),
                        18,
                        0.2,
                        0.3,
                        0.2,
                        0.6);
        return i.power;
    }

    @Override
    public void tick(MinecraftServer server) {
        for (Item i : all.values()) {
            if (i.guard < 100) i.guard++;
            if (i.safe > 0) i.safe--;
            if (i.again > 0) i.again--;
            if (i.back > 0) i.back--;
        }
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        Item i = all.get(p.getUUID());
        if (i == null || !StoryWorld.story(i.where).equals(story)) return;
        all.remove(p.getUUID());
        dirty = true;
        tell(p, false);
    }

    @Override
    public void clear() {
        all.clear();
        dirty = false;
    }

    @Override
    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public JsonArray save() {
        JsonArray out = new JsonArray();
        all.forEach((who, i) -> {
            JsonObject o = new JsonObject();
            o.addProperty("player", who.toString());
            o.addProperty("where", i.where);
            o.addProperty("dodge", i.dodge);
            o.addProperty("block", i.block);
            o.addProperty("power", i.power);
            out.add(o);
        });
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : List.copyOf(from.asList())) {
            JsonObject o = e.getAsJsonObject();
            Item i = new Item();
            i.where = o.get("where").getAsString();
            i.dodge = o.get("dodge").getAsBoolean();
            i.block = o.get("block").getAsBoolean();
            i.power = o.get("power").getAsFloat();
            all.put(UUID.fromString(o.get("player").getAsString()), i);
        }
    }
}
