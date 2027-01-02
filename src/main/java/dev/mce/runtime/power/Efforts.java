package dev.mce.runtime.power;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Effort;
import dev.mce.runtime.scene.Movers;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryWorld;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** What several players move together (D283). */
final class Efforts {
    /** Whoever is so near counts as there. */
    private static final double THERE = 48;
    /** How much slower it goes back than forth, and how much faster with one more than it takes. */
    private static final double BACK = 0.5, MORE = 0.25;
    private static final ResourceLocation POSE = ResourceLocation.fromNamespaceAndPath("mce", "push");

    private Efforts() {}

    static void tick(ServerLevel level, OpenPower o, Effort e) {
        if (o.gone >= 0 || o.finished) return;
        int had = o.holds.size();
        if (e.npc().isPresent() && o.helper == null) o.helper = new Helper(e.npc().get());
        for (var h : Map.copyOf(o.holds).entrySet()) {
            if (o.helper != null && o.helper.is(h.getKey())) continue;
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(h.getKey());
            if (p == null || !may(level, o, p, h.getValue())) lets(level, o, h.getKey());
        }
        if (o.helper != null) o.helper.tick(level, o, e);
        int need = need(level, o, e);
        double was = o.done, step = 1 / (e.holds() * 20);
        if (o.holds.size() >= need) o.done = Math.min(1, o.done + step * (1 + MORE * (o.holds.size() - need)));
        else if (e.falls() && o.holds.isEmpty() | o.holds.size() < need) o.done = Math.max(0, o.done - step * BACK);
        if (!e.mover().isEmpty() && (o.done > 0 || was > 0)) Movers.drive(level.getServer(), StoryWorld.story(o.where), e.mover(), o.done, near(level, o));
        if (o.done >= 1) finish(level, o, e);
        else if (had != o.holds.size() || was != o.done && o.age % 4 == 0 || o.age % 20 == 0 && o.needs != need) {
            o.needs = need;
            news(o, need);
        }
    }

    private static ServerPlayer near(ServerLevel level, OpenPower o) {
        return level.players().stream().min(java.util.Comparator.comparingDouble(p -> p.position().distanceToSqr(o.at))).orElse(null);
    }

    private static int need(ServerLevel level, OpenPower o, Effort e) {
        if (e.strict()) return e.need();
        int there = (int) level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && p.position().distanceTo(o.at) < THERE).count()
                + (o.helper != null && o.helper.there() ? 1 : 0);
        return Math.clamp(there, 1, e.need());
    }

    private static boolean may(ServerLevel level, OpenPower o, ServerPlayer p, int handle) {
        return p.isAlive() && !p.isSpectator() && p.level() == level && !MceServices.get().npcs().busy(p.getUUID())
                && p.position().distanceTo(o.places.get(handle)) < Effort.NEAR + 0.8;
    }

    /** @param handle which one the player takes, -1 lets go */
    static void told(ServerPlayer p, OpenPower o, int handle) {
        ServerLevel level = p.serverLevel();
        if (handle < 0) {
            lets(level, o, p.getUUID());
            return;
        }
        if (o.finished || o.gone >= 0 || handle >= o.places.size() || o.holds.containsValue(handle) || !may(level, o, p, handle)) return;
        if (o.holds.put(p.getUUID(), handle) == null) MceServices.get().animations().play(p, POSE, true, 1);
        o.who.add(p.getUUID());
        news(o, o.needs);
    }

    private static void lets(ServerLevel level, OpenPower o, UUID who) {
        if (o.holds.remove(who) == null) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(who);
        if (p != null) MceServices.get().animations().stop(p);
        news(o, o.needs);
    }

    static void end(ServerLevel level, OpenPower o) {
        for (UUID u : List.copyOf(o.holds.keySet())) lets(level, o, u);
        if (o.helper != null) o.helper.end();
        o.helper = null;
        if (!o.finished && o.what instanceof Effort e && !e.mover().isEmpty() && o.done > 0) Movers.leave(level.getServer(), StoryWorld.story(o.where), e.mover());
    }

    /** It stays as it is now; what follows is for those who have begun it and for those who have helped. */
    private static void finish(ServerLevel level, OpenPower o, Effort e) {
        o.finished = true;
        end(level, o);
        news(o, o.needs);
        for (UUID u : List.copyOf(o.who)) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(u);
            if (p != null) Actions.run(p, e.then(), o.where);
        }
    }

    private static void news(OpenPower o, int need) {
        JsonObject j = o.news();
        state(o, j, need);
        Powers.send(o, j);
    }

    static void state(OpenPower o, JsonObject j, int need) {
        JsonObject by = new JsonObject();
        o.holds.forEach((u, h) -> by.addProperty(u.toString(), h));
        j.add("holds", by);
        j.addProperty("done", o.done);
        j.addProperty("need", Math.max(1, need));
        j.addProperty("finished", o.finished);
    }

    static JsonArray places(List<Vec3> all) {
        JsonArray a = new JsonArray();
        all.forEach(v -> a.add(OpenPower.vec(v)));
        return a;
    }

    static Map<UUID, Integer> none() {
        return new HashMap<>();
    }
}
