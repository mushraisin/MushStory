package dev.mce.runtime.fight;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Play;
import dev.mce.runtime.net.FightPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.StoryPart;
import dev.mce.runtime.story.StoryWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Characters who go with the players and take orders (D82). */
public final class Companions implements StoryPart {
    private static final double FAR = 32;

    private final Map<UUID, List<CompanionRun>> all = new HashMap<>();
    private boolean dirty;

    public void start(ServerPlayer p, Play.Companion c, String where) {
        end(p, r -> r.what.npc().equals(c.npc()));
        all.computeIfAbsent(p.getUUID(), id -> new ArrayList<>()).add(new CompanionRun(c, where));
        dirty = true;
    }

    /** @param npc who stays; without one all of them */
    public void stop(ServerPlayer p, Optional<ResourceLocation> npc) {
        end(p, r -> npc.isEmpty() || npc.get().equals(r.what.npc()));
    }

    private void end(ServerPlayer p, Predicate<CompanionRun> which) {
        List<CompanionRun> mine = all.getOrDefault(p.getUUID(), List.of());
        for (CompanionRun r : List.copyOf(mine)) {
            if (!which.test(r)) continue;
            mine.remove(r);
            r.end(p);
            dirty = true;
        }
        if (mine.isEmpty()) all.remove(p.getUUID());
    }

    @Override
    public void tick(MinecraftServer server) {
        for (UUID who : List.copyOf(all.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(who);
            if (p == null || p.isDeadOrDying()) continue;
            for (CompanionRun r : List.copyOf(all.getOrDefault(who, List.of()))) r.tick(p);
        }
    }

    public boolean hurt(NpcEntity npc, DamageSource by, float amount) {
        for (var e : all.entrySet())
            for (CompanionRun r : List.copyOf(e.getValue()))
                if (r.is(npc))
                    return r.hurt(by, amount, npc.getServer().getPlayerList().getPlayer(e.getKey()));
        return false;
    }

    /** An order is about what the player looks at. */
    public void onOrder(ServerPlayer p, FightPayloads.Give g) {
        List<CompanionRun> mine = all.getOrDefault(p.getUUID(), List.of()).stream()
                .filter(r -> r.what.orders())
                .toList();
        if (mine.isEmpty() || p.isSpectator()) return;
        Vec3 eye = p.getEyePosition(), to = eye.add(p.getLookAngle().scale(FAR));
        BlockHitResult hit =
                p.level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        LivingEntity whom = null;
        if (g.order() == FightPayloads.Order.ATTACK) {
            Vec3 end = hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
            var seen = ProjectileUtil.getEntityHitResult(
                    p,
                    eye,
                    end,
                    p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                    e -> e instanceof LivingEntity l
                            && l.isAlive()
                            && mine.stream().noneMatch(r -> r.is(l)),
                    FAR * FAR);
            if (seen == null) return;
            whom = (LivingEntity) seen.getEntity();
        }
        if (g.order() == FightPayloads.Order.GO && hit.getType() == HitResult.Type.MISS) return;
        for (CompanionRun r : mine) r.order(p, g.order(), hit.getLocation(), whom);
        dirty = true;
    }

    /** @param npc empty for anybody */
    public boolean goes(UUID who, Optional<ResourceLocation> npc) {
        return all.getOrDefault(who, List.of()).stream()
                .anyMatch(r -> npc.isEmpty() || npc.get().equals(r.what.npc()));
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        end(p, r -> StoryWorld.story(r.where).equals(story));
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
        all.forEach((who, mine) -> mine.forEach(r -> Action.CODEC
                .encodeStart(JsonOps.INSTANCE, r.what)
                .result()
                .ifPresent(what -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("player", who.toString());
                    o.addProperty("where", r.where);
                    o.add("companion", what);
                    out.add(o);
                })));
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Action.CODEC.parse(JsonOps.INSTANCE, o.get("companion")).result().ifPresent(what -> {
                if (what instanceof Play.Companion c)
                    all.computeIfAbsent(UUID.fromString(o.get("player").getAsString()), id -> new ArrayList<>())
                            .add(new CompanionRun(c, o.get("where").getAsString()));
            });
        }
    }
}
