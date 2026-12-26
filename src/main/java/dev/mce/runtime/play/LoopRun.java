package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.model.Realm;
import dev.mce.data.model.VariableDecl;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryWorld;
import dev.mce.runtime.story.Travel;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** The same hours again and again: what the player knows stays, the rest is as it was. */
public final class LoopRun extends OwnRun<Realm.Loop> {
    /** The hands go back, then all is white for a moment. */
    private static final int BACK = 60, WHITE = 46;

    private long start = -1, end;
    private long left;
    private int back = -1, times;
    private String had = "", level = "";
    private float yaw, health, food;

    LoopRun(Realm.Loop what) {
        super(what);
    }

    /** How often the time has gone back. */
    public int times() {
        return times;
    }

    public void onDeath(ServerPlayer p, LivingDeathEvent e) {
        if (!what.death() || start < 0) return;
        e.setCanceled(true);
        p.setHealth(back >= WHITE ? Math.max(1, health) : 1);
        turn(p);
    }

    private void turn(ServerPlayer p) {
        if (back >= 0) return;
        back = 0;
        left = p.serverLevel().getDayTime();
        MceServices.get().scenes().stop(p);
        MceServices.get().dialogues().stop(p);
        p.stopRiding();
        p.closeContainer();
        told = null;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        o.addProperty("back", back);
        o.addProperty("times", times);
        return true;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        var world = p.serverLevel();
        if (start < 0) begin(p);
        if (back < 0) {
            if (world.getDayTime() >= end) turn(p);
            return true;
        }
        back++;
        p.setInvulnerable(true);
        p.setDeltaMovement(Vec3.ZERO);
        Sky.set(world, left + Math.round((start - left) * Sky.smooth(back / (double) WHITE)));
        if (back == WHITE) restore(p);
        if (back < BACK) return true;
        p.setInvulnerable(false);
        back = -1;
        times++;
        told = null;
        Actions.run(p, what.again(), where);
        return true;
    }

    private void begin(ServerPlayer p) {
        var world = p.serverLevel();
        what.from().ifPresent(h -> {
            Sky.set(world, Sky.next(world.getDayTime(), h));
            Sky.settle(world);
        });
        start = world.getDayTime();
        end = Sky.next(start + 1, what.to());
        level = world.dimension().location().toString();
        yaw = p.getYRot();
        health = p.getHealth();
        food = p.getFoodData().getFoodLevel();
        had = p.getInventory().save(new ListTag()).toString();
    }

    private void restore(ServerPlayer p) {
        var mce = MceServices.get();
        if (what.world()) mce.progress().world().restore(p.server, StoryWorld.story(where));
        for (ResourceLocation id : what.forget()) {
            VariableDecl d = mce.stories().current().variables().get(id);
            if (d != null) mce.variables().set(id, p.getUUID(), d.defaultValue());
            else mce.quests().reset(p, id);
        }
        if (what.items()) {
            try {
                Tag all = TagParser.parseTag("{all:" + had + "}").get("all");
                if (all instanceof ListTag list) p.getInventory().load(list);
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("The saved things cannot be read: " + had, e);
            }
        }
        p.setHealth(Math.max(1, health));
        p.getFoodData().setFoodLevel((int) food);
        p.removeAllEffects();
        p.clearFire();
        var world = p.server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, ResourceLocation.parse(level)));
        var spot = what.pos().flatMap(v -> Travel.spot(p, v, what.anchor()));
        Vec3 to = spot.map(Travel.Spot::pos).orElse(from);
        p.teleportTo(
                spot.map(Travel.Spot::level).orElse(world != null ? world : p.serverLevel()), to.x, to.y, to.z, yaw, 0);
        Sky.settle(p.serverLevel());
    }

    @Override
    protected void end(ServerPlayer p) {
        if (back >= 0) p.setInvulnerable(false);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("start", start);
        o.addProperty("end", end);
        o.addProperty("left", left);
        o.addProperty("back", back);
        o.addProperty("times", times);
        o.addProperty("had", had);
        o.addProperty("level", level);
        o.addProperty("yaw", yaw);
        o.addProperty("health", health);
        o.addProperty("food", food);
    }

    @Override
    protected void load(JsonObject o) {
        start = o.get("start").getAsLong();
        end = o.get("end").getAsLong();
        left = o.get("left").getAsLong();
        back = o.get("back").getAsInt();
        times = o.get("times").getAsInt();
        had = o.get("had").getAsString();
        level = o.get("level").getAsString();
        yaw = o.get("yaw").getAsFloat();
        health = o.get("health").getAsFloat();
        food = o.get("food").getAsFloat();
    }
}
