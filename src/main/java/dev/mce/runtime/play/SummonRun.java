package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.mce.data.model.Action;
import dev.mce.data.model.Force;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Travel;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/** Beings around a place, until all of them are beaten (D201). A kind that is not there any more counts as beaten. */
final class SummonRun extends OwnRun<Force.Summon> {
    private final Map<UUID, BlockPos> all = new HashMap<>();
    private ResourceKey<net.minecraft.world.level.Level> level;
    private boolean won;

    SummonRun(Force.Summon what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (level != null) return true;
        var at = Travel.spot(p, new V3(0, 0, 0), what.anchor());
        if (at.isEmpty()) return false;
        ServerLevel in = at.get().level();
        level = in.dimension();
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(what.entity().orElseThrow());
        if (type.isEmpty()) {
            LogUtils.getLogger().warn("No being {}: the story goes on without it", what.entity().get());
            return true;
        }
        double turn = in.getRandom().nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < what.count(); i++) {
            double a = turn + i * Mth.TWO_PI / what.count(), far = what.radius() * (0.6 + 0.4 * in.getRandom().nextDouble());
            Vec3 want = at.get().pos().add(Math.cos(a) * far, 0, Math.sin(a) * far), to = Fragments.ground(in, want, 5);
            Entity e = type.get().create(in);
            if (e == null) continue;
            Vec3 pos = to != null ? to : at.get().pos();
            e.moveTo(pos.x, pos.y, pos.z, in.getRandom().nextFloat() * 360, 0);
            if (e instanceof Mob m) {
                m.finalizeSpawn(in, in.getCurrentDifficultyAt(e.blockPosition()), MobSpawnType.EVENT, null);
                m.setPersistenceRequired();
                if (what.angry()) m.setTarget(p);
            }
            if (in.addFreshEntity(e)) all.put(e.getUUID(), e.blockPosition());
        }
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        ServerLevel in = level == null ? null : p.server.getLevel(level);
        if (in == null || p.tickCount % 5 != 0) return true;
        all.entrySet().removeIf(x -> {
            Entity e = in.getEntity(x.getKey());
            if (e == null) return in.isPositionEntityTicking(x.getValue()); // else its place is asleep
            x.setValue(e.blockPosition());
            return e instanceof LivingEntity l && l.isDeadOrDying();
        });
        won = all.isEmpty();
        return !won;
    }

    @Override
    protected List<Action> over() {
        return won ? what.then() : List.of();
    }

    @Override
    protected void end(ServerPlayer p) {
        ServerLevel in = level == null ? null : p.server.getLevel(level);
        for (UUID id : all.keySet()) if (in != null && in.getEntity(id) != null) in.getEntity(id).discard();
    }

    @Override
    protected void save(JsonObject o) {
        if (level == null) return;
        o.addProperty("in", level.location().toString());
        JsonArray list = new JsonArray();
        all.forEach((id, at) -> list.add(id + " " + at.asLong()));
        o.add("all", list);
    }

    @Override
    protected void load(JsonObject o) {
        if (!o.has("in")) return;
        level = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(o.get("in").getAsString()));
        o.getAsJsonArray("all").forEach(x -> {
            String[] v = x.getAsString().split(" ");
            all.put(UUID.fromString(v[0]), BlockPos.of(Long.parseLong(v[1])));
        });
    }
}
