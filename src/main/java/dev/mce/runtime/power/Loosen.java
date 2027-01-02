package dev.mce.runtime.power;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.model.Loose;
import dev.mce.data.model.Shove;
import dev.mce.runtime.physics.Bodies;
import dev.mce.runtime.save.PlayedWatch;
import dev.mce.runtime.scene.LooseWay;
import dev.mce.runtime.story.Actions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What {@link Loose} things do in the world (D289). Their blocks are kept, so they can stand again where they stood. */
public final class Loosen {
    /** So near somebody has to be before anything comes loose, and so far the eyes reach a thing that is dragged. */
    private static final double NEAR = 72, REACH = 5;
    /** Blocks a second from which it is heard and can hurt, and with which it hits fully. */
    private static final double HARD = 3.5, FULL = 12;
    /** How hard a player pulls, in usual blocks it can hold up. */
    private static final double STRONG = 24;
    /** Ticks it has to lie still, ticks after which that is not waited for any more, and ticks it may be missing. */
    private static final int STILL = 15, LONGEST = 30 * 20, MISSING = 100;

    private static final double OUT = 1.5;

    private record Grab(Bodies.Tie tie, double far) {}

    /** One of them now. */
    private static final class Now {
        LooseBlocks blocks;
        UUID body;
        /** Where it is held, as a place of its own, and in the world. */
        Vec3 own, hook;
        /** Where it was seen last: only there it can be missed. */
        Vec3 last;

        Bodies.Tie tie;
        final Map<UUID, Grab> grabs = new HashMap<>();
        final Map<UUID, Integer> hurt = new HashMap<>();
        Vec3 speed = Vec3.ZERO;
        int still, missing, since, heard;
        boolean told;
        /** A door stands in its frame until somebody moves it: then it comes out as far as it is thick, and turns there. */
        boolean opens;
        /** 1 when it is out, {@link #OUT} when it turns. */
        double slid;
        /** What pushed it while it was still in there. */
        Vec3 later = Vec3.ZERO;
    }

    private Loosen() {}

    private static Now now(ServerLevel level, OpenPower o) {
        if (o.state instanceof Now n) return n;
        Now n = new Now();
        o.state = n;
        if (o.kept.isEmpty()) return n;
        try {
            CompoundTag k = TagParser.parseTag(o.kept);
            n.blocks = LooseBlocks.load(level, k);
            if (k.hasUUID("body")) n.body = k.getUUID("body");
            n.own = vec(k, "own");
            n.hook = vec(k, "hook");
            n.last = vec(k, "last");
            n.slid = k.getDouble("slid");
            n.opens = n.slid > 0;
        } catch (CommandSyntaxException e) {
            o.kept = "";
        }
        return n;
    }

    private static Vec3 vec(CompoundTag t, String name) {
        return new Vec3(t.getDouble(name + "X"), t.getDouble(name + "Y"), t.getDouble(name + "Z"));
    }

    /** What of it goes to the disk. */
    static String kept(OpenPower o) {
        if (o.state instanceof Now n && n.blocks != null) keep(o, n);
        return o.kept;
    }

    private static void keep(OpenPower o, Now n) {
        CompoundTag k = n.blocks.save();
        if (n.body != null) k.putUUID("body", n.body);
        Map.of("own", n.own, "hook", n.hook, "last", n.last).forEach((s, v) -> {
            k.putDouble(s + "X", v.x);
            k.putDouble(s + "Y", v.y);
            k.putDouble(s + "Z", v.z);
        });
        k.putDouble("slid", n.slid);
        o.kept = k.toString();
    }

    private static Vec3 place(OpenPower o, int i) {
        return o.places.get(Math.min(i, o.places.size() - 1));
    }

    // --- all the time ---

    static void tick(ServerLevel level, OpenPower o, Loose l) {
        if (o.gone >= 0) return;
        Now n = now(level, o);
        if (!Bodies.there()) {
            if (n.blocks != null) { // the other mod has been taken out of the game meanwhile
                n.blocks.back(level);
                n.blocks = null;
                if (n.body != null) Powers.get(level.getServer()).ghosts.put(n.body, level.dimension()); // for the day it is there again
                n.body = null;
                o.kept = "";
            }
            if (!n.told) tell(level);
            n.told = true;
            done(level, o, l);
            return;
        }
        Vec3 at = n.body == null ? o.at : n.last;
        if (level.players().stream().noneMatch(p -> p.position().distanceToSqr(at) < NEAR * NEAR) || !level.isLoaded(BlockPos.containing(at))) {
            o.age--; // its time stands still too
            return;
        }
        if (n.blocks == null) {
            makes(level, o, l, n);
            return;
        }
        if (!Bodies.get().has(level, n.body)) {
            if (++n.missing > MISSING) lost(level, o, l, n);
            return;
        }
        n.missing = 0;
        n.since++;
        if (l.holds() != Loose.Holds.FALLS && (n.tie == null || !n.tie.holds())) n.tie = ties(level, l, n);
        if (l.holds() == Loose.Holds.FLOATS && n.tie != null) n.tie.move(n.hook.add(0, 0.18 * Math.sin(o.age / 22.0), 0));
        if (l.holds() == Loose.Holds.DOOR && n.tie != null) opens(level, l, n);
        if (n.grabs.entrySet().removeIf(g -> !drags(level, n, g.getKey(), g.getValue()))) news(o, n);
        moves(level, l, n);
        if (!o.finished && there(level, o, l, n)) done(level, o, l);
        AABB room = Bodies.get().room(level, n.body);
        if (room != null) n.last = room.getCenter();
        if (room != null && room.maxY < level.getMinBuildHeight() - 16) lost(level, o, l, n);
    }

    private static void makes(ServerLevel level, OpenPower o, Loose l, Now n) {
        BlockState of = l.block().flatMap(BuiltInRegistries.BLOCK::getOptional).map(Block::defaultBlockState).orElse(null);
        LooseBlocks b = LooseBlocks.look(level, place(o, 0), place(o, 1), of);
        if (b.solid().isEmpty()) { // there is nothing: whoever waits must not wait for ever
            done(level, o, l);
            return;
        }
        AABB room = b.room();
        b.stands(level);
        UUID[] made = new UUID[1];
        PlayedWatch.quietly(() -> made[0] = Bodies.get().make(level, b.solid()));
        if (made[0] == null) {
            b.back(level);
            done(level, o, l);
            return;
        }
        n.blocks = b;
        n.body = made[0];
        n.hook = l.hook().isPresent() ? place(o, 2) : hook(level, l, room, place(o, 0), l.push().isPresent() ? place(o, 3) : null);
        n.own = Bodies.get().in(level, n.body, n.hook);
        n.last = room.getCenter();
        keep(o, n);
        n.tie = l.holds() == Loose.Holds.FALLS ? null : ties(level, l, n);
        if (l.push().isPresent()) {
            Vec3 way = place(o, 3).subtract(room.getCenter());
            if (way.lengthSqr() > 1e-4) pushes(level, l, n, way.normalize().scale(l.speed()), Vec3.ZERO);
        }
        Powers.send(o, o.seen());
    }

    /** Where it hangs when nothing else is said: the next block above it, its edge, its middle. */
    private static Vec3 hook(ServerLevel level, Loose l, AABB room, Vec3 from, Vec3 push) {
        Vec3 c = room.getCenter();
        return switch (l.holds()) {
            case ROPE -> {
                int y = Mth.floor(room.maxY), up = y;
                while (up < y + 16 && level.getBlockState(BlockPos.containing(c.x, up, c.z)).isAir()) up++;
                yield new Vec3(c.x, up < y + 16 ? up : y + 3, c.z);
            }
            default -> LooseWay.hook(l, room, from, push);
        };
    }

    private static Bodies.Tie ties(ServerLevel level, Loose l, Now n) {
        AABB room = n.blocks.room();
        return switch (l.holds()) {
            case ROPE -> Bodies.get().tie(level, n.body, Bodies.By.ROPE, n.own, n.hook, Vec3.ZERO, 0);
            case DOOR -> {
                Vec3 out = LooseWay.out(room, n.hook);
                yield Bodies.get().tie(level, n.body, n.slid < OUT ? Bodies.By.STIFF : Bodies.By.HINGE, n.own.subtract(out), hinge(n, out), new Vec3(0, 1, 0), 0);
            }
            case WHEEL -> Bodies.get().tie(level, n.body, Bodies.By.HINGE, n.own, n.hook, room.getXsize() <= room.getZsize() ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1), 0);
            case FLOATS -> Bodies.get().tie(level, n.body, Bodies.By.SPRING, n.own, n.hook, Vec3.ZERO, 0);
            case FALLS -> null;
        };
    }

    private static Vec3 hinge(Now n, Vec3 out) {
        return n.hook.subtract(out.scale(Math.max(0, 1 - n.slid))).add(0, 0.02 * Math.min(1, n.slid), 0);
    }

    private static void opens(ServerLevel level, Loose l, Now n) {
        if (!n.grabs.isEmpty()) n.opens = true;
        if (!n.opens || n.slid >= OUT) return;
        if (n.slid == 0) level.playSound(null, n.hook.x, n.hook.y, n.hook.z, net.minecraft.sounds.SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1, 0.55f);
        n.slid += 1 / 8.0;
        n.tie.move(hinge(n, LooseWay.out(n.blocks.room(), n.hook)));
        if (n.slid < OUT) return;
        n.tie.cut();
        n.tie = ties(level, l, n);
        Bodies.get().push(level, n.body, n.later, Vec3.ZERO);
        n.later = Vec3.ZERO;
    }

    private static void pushes(ServerLevel level, Loose l, Now n, Vec3 by, Vec3 turn) {
        if (l.holds() != Loose.Holds.DOOR || n.slid >= OUT) Bodies.get().push(level, n.body, by, turn);
        else {
            n.opens = true;
            n.later = n.later.add(by);
        }
    }

    /** It is heard when it strikes something, and hurts whoever is before it. */
    private static void moves(ServerLevel level, Loose l, Now n) {
        Vec3 v = Bodies.get().speed(level, n.body), was = n.speed;
        n.speed = v;
        n.still = v.lengthSqr() < 0.02 ? n.still + 1 : 0;
        if (n.heard > 0) n.heard--;
        AABB room = Bodies.get().room(level, n.body);
        if (room == null) return;
        if (was.length() > HARD && was.subtract(v).length() > HARD * 0.7 && n.heard == 0) {
            n.heard = 8;
            BlockState of = n.blocks.state(level.random);
            Vec3 low = new Vec3(room.getCenter().x, room.minY + 0.1, room.getCenter().z);
            float loud = (float) Math.clamp(was.length() / 10, 0.5, 2.5);
            var sound = of.getSoundType(level, BlockPos.containing(low), null);
            level.playSound(null, low.x, low.y, low.z, sound.getBreakSound(), SoundSource.BLOCKS, loud, 0.55f + level.random.nextFloat() * 0.15f);
            level.playSound(null, low.x, low.y, low.z, sound.getFallSound(), SoundSource.BLOCKS, loud, 0.5f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, of), low.x, low.y, low.z, (int) (20 * loud), room.getXsize() / 3, 0.1, room.getZsize() / 3, 0.1);
        }
        n.hurt.replaceAll((u, t) -> t - 1);
        n.hurt.values().removeIf(t -> t <= 0);
        double hard = Math.max(was.length(), v.length());
        if (l.harm() <= 0 || hard < HARD) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, room.inflate(0.25), e -> e.isAlive() && !n.grabs.containsKey(e.getUUID()))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(room.getCenter());
            if (to.dot(was) < 0 || n.hurt.putIfAbsent(e.getUUID(), 20) != null) continue; // it goes away from there
            e.hurt(level.damageSources().generic(), (float) (l.harm() * Math.min(1, hard / FULL)));
            e.push(was.x * 0.06, 0.15, was.z * 0.06);
            e.hurtMarked = true;
        }
    }

    private static boolean there(ServerLevel level, OpenPower o, Loose l, Now n) {
        if (l.goal().isPresent()) {
            AABB room = Bodies.get().room(level, n.body);
            return room != null && room.inflate(0.3).contains(place(o, 4)) && n.since > 10;
        }
        return !l.awaited() || n.since > 20 && n.still > STILL || n.since > LONGEST;
    }

    private static void done(ServerLevel level, OpenPower o, Loose l) {
        if (o.finished) return;
        o.finished = true;
        Powers.send(o, o.seen());
        for (UUID u : List.copyOf(o.who)) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(u);
            if (p != null) Actions.run(p, l.then(), o.where);
        }
    }

    /** It has fallen out of the world, or something else has taken it: the story goes on. */
    private static void lost(ServerLevel level, OpenPower o, Loose l, Now n) {
        done(level, o, l);
        Powers.over(level.getServer(), o);
    }

    /** Only for those who build: players have nothing from it. */
    private static void tell(ServerLevel level) {
        for (ServerPlayer p : level.players()) if (p.gameMode.isCreative() && p.hasPermissions(2)) p.displayClientMessage(Component.translatable("mce.play.loose.missing"), false);
    }

    // --- its end ---

    static void end(ServerLevel level, OpenPower o) {
        if (!(o.what instanceof Loose l)) return;
        Now n = now(level, o);
        if (n.blocks == null) return;
        n.grabs.values().forEach(g -> g.tie.cut());
        if (n.tie != null) n.tie.cut();
        if (Bodies.there() && Bodies.get().has(level, n.body)) {
            AABB room = Bodies.get().room(level, n.body);
            Vec3 c = room == null ? o.at : room.getCenter();
            level.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 14, 0.6, 0.6, 0.6, 0.02);
            PlayedWatch.quietly(() -> Bodies.get().remove(level, n.body));
        } else if (n.body != null) {
            Powers.get(level.getServer()).ghosts.put(n.body, level.dimension());
        }
        n.blocks.back(level);
        if (!l.back()) n.blocks.gone(level, o.where);
        n.blocks = null;
        n.body = null;
        o.kept = "";
    }

    /** Those whose blocks stand again already, though they were far away from everybody then. */
    static void sweep(MinecraftServer server, Powers all) {
        if (Bodies.there() && all.ghosts.entrySet().removeIf(g -> {
            ServerLevel level = server.getLevel(g.getValue());
            if (level == null || !Bodies.get().has(level, g.getKey())) return false;
            PlayedWatch.quietly(() -> Bodies.get().remove(level, g.getKey()));
            return true;
        })) all.setDirty();
    }

    // --- hands ---

    /** What the client of a player says: {@code grab} is a place of the thing itself, false lets go; {@code throws} with a blow. */
    static void told(ServerPlayer p, OpenPower o, Loose l, JsonObject j) {
        ServerLevel level = p.serverLevel();
        Now n = now(level, o);
        Grab had = n.grabs.remove(p.getUUID());
        if (had != null) had.tie.cut();
        if (!j.get("grab").isJsonArray()) {
            if (had != null && j.has("throws") && Bodies.there() && Bodies.get().has(level, n.body)) {
                double k = Math.min(1, STRONG / 2 / Math.max(1, Bodies.get().weight(level, n.body)));
                if (n.tie != null) k = Math.max(k, 0.5); // what hangs or turns is easy to move, however heavy
                n.hurt.put(p.getUUID(), 20); // not by their own push
                pushes(level, l, n, p.getLookAngle().scale(9 * k), Vec3.ZERO);
            }
            if (had != null) news(o, n);
            return;
        }
        if (!l.drag() || o.gone >= 0 || n.body == null || !Bodies.there() || !Bodies.get().has(level, n.body) || !p.getMainHandItem().isEmpty()) return;
        var a = j.getAsJsonArray("grab");
        Vec3 own = new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
        Vec3 at = Bodies.get().out(level, n.body, own, 1);
        double far = at.distanceTo(p.getEyePosition());
        if (!Double.isFinite(far) || far > REACH + 1) return;
        Bodies.Tie tie = Bodies.get().tie(level, n.body, Bodies.By.SPRING, own, at, Vec3.ZERO, n.tie == null ? STRONG : Math.max(STRONG, 3 * Bodies.get().weight(level, n.body)));
        if (tie == null) return;
        n.grabs.put(p.getUUID(), new Grab(tie, Math.clamp(far, 1.8, 3.2)));
        o.who.add(p.getUUID());
        news(o, n);
    }

    private static boolean drags(ServerLevel level, Now n, UUID who, Grab g) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(who);
        AABB room = Bodies.get().room(level, n.body);
        boolean on = p != null && p.isAlive() && !p.isSpectator() && p.level() == level && p.getMainHandItem().isEmpty() && g.tie.holds()
                && room != null && room.inflate(REACH + 1.5).contains(p.getEyePosition());
        if (on) g.tie.move(p.getEyePosition().add(p.getLookAngle().scale(g.far)));
        else g.tie.cut();
        return on;
    }

    private static void news(OpenPower o, Now n) {
        JsonObject j = o.news();
        state(o, n, j);
        Powers.send(o, j);
    }

    private static void state(OpenPower o, Now n, JsonObject j) {
        var by = new com.google.gson.JsonArray();
        n.grabs.keySet().forEach(u -> by.add(u.toString()));
        j.add("grabs", by);
        j.addProperty("finished", o.finished);
    }

    static void state(OpenPower o, JsonObject j) {
        j.add("places", Efforts.places(o.places));
        if (!(o.state instanceof Now n) || n.body == null) return;
        j.addProperty("body", n.body.toString());
        j.add("own", OpenPower.vec(n.own));
        j.add("hook", OpenPower.vec(n.hook));
        LooseBlocks.Shines lamp = n.blocks.shines();
        if (lamp != null) { // it has not turned yet when its blocks were taken, so places of its own are only moved
            j.add("lamp", OpenPower.vec(lamp.at().subtract(n.hook).add(n.own)));
            j.addProperty("lamps", lamp.many());
            j.addProperty("of", Block.getId(lamp.block()));
        }
        state(o, n, j);
    }

    // --- a blow ---

    /** At once, for all that are loose now. */
    public static void shove(ServerLevel level, Vec3 at, Shove s, String story) {
        if (s.puff()) {
            level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.3, at.z, 20, 0.5, 0.2, 0.5, 0.15);
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 40, s.radius() / 6, 0.3, s.radius() / 6, 0.12);
            level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.BLOCKS, 2, 0.7f);
        }
        if (!Bodies.there()) return;
        for (OpenPower o : Powers.ofStory(level.getServer(), story)) {
            if (!(o.what instanceof Loose l) || o.level != level.dimension() || o.gone >= 0) continue;
            boolean named = !s.called().isEmpty();
            if (named && !l.called().equals(s.called())) continue;
            Now n = now(level, o);
            if (n.body == null || !Bodies.get().has(level, n.body)) continue;
            Vec3 way = Bodies.get().room(level, n.body).getCenter().subtract(at);
            double far = way.length(), much = named ? 1 : 1 - far / s.radius();
            if (much <= 0) continue;
            Vec3 by = (far < 1e-3 ? new Vec3(0, 1, 0) : way.scale((s.pull() ? -1 : 1) / far)).add(0, s.lift(), 0).normalize().scale(s.speed() * much);
            pushes(level, l, n, by, new Vec3(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian()).scale(0.4 * much));
        }
    }

    /** For tests: where the middle of it is, or null. */
    public static Vec3 middle(ServerLevel level, String story, String name) {
        for (OpenPower o : Powers.ofStory(level.getServer(), story))
            if (o.what.called().equals(name) && o.state instanceof Now n && n.body != null && Bodies.there() && Bodies.get().has(level, n.body))
                return Bodies.get().room(level, n.body).getCenter();
        return null;
    }
}
