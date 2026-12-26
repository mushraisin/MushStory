package dev.mce.runtime.fight;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Play;
import dev.mce.runtime.npc.Guests;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.story.StoryPart;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

/** All fights that go on (D79). After a restart of the server each begins anew, with the whole health. */
public final class StoryFights implements StoryPart {
    private final List<FightRun> all = new ArrayList<>();
    /** Those who came only for the fight and have fallen. */
    private final Map<NpcEntity, Integer> fallen = new HashMap<>();

    private boolean dirty;

    /** The character is looked for around the player; somebody who has just appeared is found a moment later. */
    public void start(ServerPlayer p, Play.Boss b, String where) {
        end(f -> f.what.npc().equals(b.fight().npc()) && f.owner.equals(p.getUUID()));
        FightRun f = new FightRun(p.getUUID(), b.fight(), where, p.level().dimension(), p.position());
        all.add(f);
        dirty = true;
    }

    private void end(java.util.function.Predicate<FightRun> which) {
        for (FightRun f : List.copyOf(all))
            if (which.test(f)) {
                all.remove(f);
                f.end();
                if (f.npc() != null) Guests.leave(f.npc());
                dirty = true;
            }
    }

    @Override
    public void tick(MinecraftServer server) {
        fallen.replaceAll((npc, left) -> left - 1);
        fallen.entrySet().removeIf(e -> {
            if (e.getValue() <= 0) Guests.leave(e.getKey());
            return e.getValue() <= 0;
        });
        for (FightRun f : List.copyOf(all)) {
            if (!all.contains(f)) continue; // what another one has run may have ended it
            if (f.tick(server)) continue;
            all.remove(f);
            f.end();
            dirty = true;
            f.won(server);
            if (Guests.is(f.npc())) fallen.put(f.npc(), 60);
        }
    }

    /** A character who fights is hit. */
    public boolean hurt(NpcEntity npc, DamageSource by, float amount) {
        for (FightRun f : all) if (f.is(npc)) return f.hurt(by, amount);
        return false;
    }

    boolean has(NpcEntity npc) {
        return all.stream().anyMatch(f -> f.is(npc));
    }

    /** A block in time: whoever has struck is open for a moment. */
    void stagger(NpcEntity npc) {
        for (FightRun f : all) if (f.is(npc)) f.stagger();
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        end(f -> f.owner.equals(p.getUUID()) && f.story().equals(story));
    }

    public boolean fights(UUID who) {
        return all.stream().anyMatch(f -> f.owner.equals(who));
    }

    @Override
    public void clear() {
        all.clear();
        fallen.clear();
        dirty = false;
    }

    @Override
    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    // --- save ---

    @Override
    public JsonArray save() {
        JsonArray out = new JsonArray();
        for (FightRun f : all)
            Action.CODEC
                    .encodeStart(JsonOps.INSTANCE, new Play.Boss(f.what))
                    .result()
                    .ifPresent(what -> {
                        JsonObject o = new JsonObject();
                        o.addProperty("player", f.owner.toString());
                        o.addProperty("where", f.where);
                        o.addProperty("level", f.level.location().toString());
                        o.addProperty("x", f.home.x);
                        o.addProperty("y", f.home.y);
                        o.addProperty("z", f.home.z);
                        o.add("boss", what);
                        out.add(o);
                    });
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            Action.CODEC.parse(JsonOps.INSTANCE, o.get("boss")).result().ifPresent(what -> {
                if (what instanceof Play.Boss b)
                    all.add(new FightRun(
                            UUID.fromString(o.get("player").getAsString()),
                            b.fight(),
                            o.get("where").getAsString(),
                            ResourceKey.create(
                                    Registries.DIMENSION,
                                    ResourceLocation.parse(o.get("level").getAsString())),
                            new Vec3(
                                    o.get("x").getAsDouble(),
                                    o.get("y").getAsDouble(),
                                    o.get("z").getAsDouble())));
            });
        }
    }
}
