package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Defend;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** One defence in the world (D270); all players who have it share this one. */
final class DefendWar {
    /** Nobody is nearer than that: everything waits. */
    private static final double FAR = 72;
    private static final double AROUND = 16;

    final Defend what;
    ServerLevel level;
    /** What is guarded; where the first player stood when it is nobody and nothing. */
    Vec3 place;
    NpcEntity npc;
    List<Vec3> spots = List.of();

    final Map<UUID, BlockPos> foes = new LinkedHashMap<>();
    private final Set<UUID> ready = new HashSet<>();
    /** Who is in it, and whether they are on their feet. */
    final Map<UUID, Boolean> players = new HashMap<>();

    /** The wave that comes or fights, from 0. */
    int wave;
    boolean fights;
    /** Until it comes, in ticks. */
    int left;
    /** How many of them there were. */
    int of;
    float health;
    /** 1 won, -1 lost. */
    int over;

    private int age, cracks = -1;

    DefendWar(Defend what) {
        this.what = what;
        health = what.health();
        left = what.waves().isEmpty() ? 0 : Math.max(20, what.waves().get(0).quiet());
    }

    boolean guards() {
        return what.npc().isPresent() || what.at().isPresent();
    }

    private boolean near() {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.distanceToSqr(place) < FAR * FAR) return true;
        return false;
    }

    /** One tick of all of it; the players have said how they are before. */
    void tick() {
        if (over != 0 || level == null) return;
        if (!guards() && !players.isEmpty() && !players.containsValue(true)) {
            lose();
            return;
        }
        if (npc != null) place = npc.position();
        if (!near() || !level.isPositionEntityTicking(BlockPos.containing(place))) return;
        age++;
        if (fights) fight();
        else if (--left <= 0) come();
        else if (left % 20 == 0 && left <= 60) sound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), place, 1.2f, 0.5f);
        if (age % 10 == 0) crack();
    }

    // --- a wave comes ---

    private void come() {
        if (wave >= what.waves().size()) {
            over = 1;
            return;
        }
        Defend.Wave w = what.waves().get(wave);
        fights = true;
        foes.clear();
        ready.clear();
        int n = 0;
        for (Defend.Foe f : w.foes()) {
            int count = what.grows() ? Mth.ceil(f.count() * (1 + 0.5 * Math.max(0, players.size() - 1))) : f.count();
            for (int i = 0; i < count; i++) spawn(f, n++);
        }
        of = foes.size();
        for (Vec3 s : spots) sound(SoundEvents.RAVAGER_ROAR, s, 1.1f, 0.7f);
        sound(SoundEvents.RAID_HORN.value(), place, 32, 1);
    }

    private Vec3 begin(int n) {
        var random = level.getRandom();
        if (spots.isEmpty()) {
            double a = random.nextDouble() * Mth.TWO_PI;
            return place.add(Math.cos(a) * AROUND, 0, Math.sin(a) * AROUND);
        }
        return spots.get(n % spots.size()).add(random.nextDouble() * 3 - 1.5, 0, random.nextDouble() * 3 - 1.5);
    }

    private void spawn(Defend.Foe f, int n) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(f.entity()); // of a mod that is not there any more: nobody comes
        Entity e = type.map(t -> t.create(level)).orElse(null);
        if (e == null) return;
        Vec3 want = begin(n), to = Fragments.ground(level, want, 8);
        if (to == null) to = spots.isEmpty() ? place : spots.get(n % spots.size());
        Vec3 look = place.subtract(to);
        e.moveTo(to.x, to.y, to.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 0);
        if (e instanceof Mob m) DefendFoes.dress(m, level, f);
        if (level.addFreshEntity(e)) foes.put(e.getUUID(), e.blockPosition());
    }

    // --- it fights ---

    private void fight() {
        List<Mob> there = new ArrayList<>();
        foes.entrySet().removeIf(x -> {
            Entity e = level.getEntity(x.getKey());
            if (e == null) return level.isPositionEntityTicking(x.getValue()); // else its place is asleep
            x.setValue(e.blockPosition());
            if (e instanceof LivingEntity l && l.isDeadOrDying()) return true;
            if (e instanceof Mob m) there.add(m);
            return false;
        });
        for (Mob m : there) {
            if (ready.add(m.getUUID())) DefendFoes.minds(m);
            float hit = DefendFoes.goes(m, this, age);
            if (hit > 0) hurt(m, hit);
            if (over != 0) return;
        }
        if (age % 40 == 0 && foes.size() <= Math.max(1, of / 5)) DefendFoes.shown(there); // nobody has to be looked for
        if (!foes.isEmpty()) return;
        fights = false;
        wave++;
        if (wave >= what.waves().size()) {
            over = 1;
            sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, place, 1, 1);
            return;
        }
        left = Math.max(20, what.waves().get(wave).quiet());
        health = Math.min(what.health(), health + what.health() * what.mends() / 100f);
        sound(SoundEvents.BELL_BLOCK, place, 2, 0.8f);
    }

    /** Something is taken from what is guarded. */
    void hurt(Entity by, float much) {
        if (!guards() || over != 0) return;
        health -= much;
        if (npc != null) level.broadcastDamageEvent(npc, by instanceof LivingEntity l ? level.damageSources().mobAttack(l) : level.damageSources().generic());
        else {
            var block = level.getBlockState(block());
            sound(block.isAir() ? SoundEvents.SHIELD_BLOCK : block.getSoundType(level, block(), by).getHitSound(), place, 1, 0.8f);
            if (!block.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), place.x, place.y + 0.6, place.z, 14, 0.4, 0.4, 0.4, 0.1);
        }
        crack();
        if (health <= 0) lose();
    }

    private void lose() {
        health = 0;
        over = -1;
        sound(SoundEvents.RAVAGER_STUNNED, place, 1.5f, 0.6f);
    }

    /** The block that stands for the place. */
    BlockPos block() {
        BlockPos at = BlockPos.containing(place.add(0, 0.1, 0));
        return level.getBlockState(at).isAir() ? at.below() : at;
    }

    /** A block that is guarded gets cracks as if somebody were breaking it. */
    private void crack() {
        if (what.npc().isPresent() || what.at().isEmpty()) return;
        int now = health >= what.health() ? -1 : Mth.clamp((int) ((1 - health / what.health()) * 10), 0, 9);
        if (now == cracks && age % 200 != 0) return;
        cracks = now;
        level.destroyBlockProgress(id(), block(), now);
    }

    /** No entity has a number below zero. */
    private int id() {
        return -2 - Math.floorMod(block().hashCode(), 1 << 28);
    }

    private void sound(SoundEvent s, Vec3 at, float loud, float high) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, loud, high);
    }

    /** The last player of it is out. */
    void end() {
        if (level == null) return;
        for (UUID id : foes.keySet()) if (level.getEntity(id) != null) level.getEntity(id).discard();
        if (cracks >= 0) level.destroyBlockProgress(id(), block(), -1);
    }

    // --- what is kept and told ---

    void save(JsonObject o) {
        o.addProperty("wave", wave);
        o.addProperty("fights", fights);
        o.addProperty("left", left);
        o.addProperty("of", of);
        o.addProperty("health", health);
        JsonArray all = new JsonArray();
        foes.forEach((id, at) -> all.add(id + " " + at.asLong()));
        o.add("foes", all);
    }

    void load(JsonObject o) {
        if (!o.has("wave")) return;
        wave = o.get("wave").getAsInt();
        fights = o.get("fights").getAsBoolean();
        left = o.get("left").getAsInt();
        of = o.get("of").getAsInt();
        health = o.get("health").getAsFloat();
        o.getAsJsonArray("foes").forEach(x -> {
            String[] v = x.getAsString().split(" ");
            foes.put(UUID.fromString(v[0]), BlockPos.of(Long.parseLong(v[1])));
        });
    }

    void tell(JsonObject o) {
        o.addProperty("wave", Math.min(wave, what.waves().size() - 1));
        o.addProperty("fights", fights);
        o.addProperty("left", (left + 19) / 20);
        o.addProperty("part", Math.max(0, health / what.health()));
        o.addProperty("guards", guards());
        o.add("place", OwnRun.json(List.of(place)).get(0));
        o.add("spots", OwnRun.json(spots));
        o.addProperty("of", of);
        JsonArray ids = new JsonArray();
        for (UUID id : foes.keySet()) ids.add(level.getEntity(id) == null ? -1 : level.getEntity(id).getId());
        o.add("foes", ids);
    }
}
