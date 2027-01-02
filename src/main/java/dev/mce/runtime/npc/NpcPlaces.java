package dev.mce.runtime.npc;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Where the characters of the stories stand in this world, also those far away that are not loaded (D146). */
public final class NpcPlaces extends SavedData {
    private static final String NAME = "mce_npcs";

    private record Place(ResourceLocation npc, ResourceKey<Level> in, Vec3 at) {
        static Optional<Place> read(CompoundTag n) {
            ResourceLocation id = ResourceLocation.tryParse(n.getString("id")),
                    in = ResourceLocation.tryParse(n.getString("in"));
            if (id == null || in == null) return Optional.empty();
            Vec3 at = new Vec3(n.getDouble("x"), n.getDouble("y"), n.getDouble("z"));
            return Optional.of(new Place(id, ResourceKey.create(Registries.DIMENSION, in), at));
        }

        CompoundTag write() {
            CompoundTag n = new CompoundTag();
            n.putString("id", npc.toString());
            n.putString("in", in.location().toString());
            n.putDouble("x", at.x);
            n.putDouble("y", at.y);
            n.putDouble("z", at.z);
            return n;
        }
    }

    private final Map<UUID, Place> all = new HashMap<>();
    /** Taken away while nobody was near: they go as soon as they are loaded. */
    private final Set<UUID> gone = new HashSet<>();
    /** Who has died, and where they lived (D182). */
    private final Map<ResourceLocation, Place> dead = new HashMap<>();
    /** Of these the ones a story had put there. */
    private final Set<ResourceLocation> guests = new HashSet<>();

    public static NpcPlaces get(MinecraftServer server) {
        return server.overworld()
                .getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(NpcPlaces::new, NpcPlaces::load), NAME);
    }

    public static void listen(IEventBus bus) {
        bus.addListener((EntityJoinLevelEvent e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getEntity() instanceof NpcEntity npc)
                if (get(level.getServer()).comes(level, npc, e.loadedFromDisk())) e.setCanceled(true);
        });
        bus.addListener((EntityLeaveLevelEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof NpcEntity npc)) return;
            var why = npc.getRemovalReason();
            NpcPlaces places = get(level.getServer());
            if ((why == null || !why.shouldDestroy()) && npc.shouldBeSaved()) {
                places.at(level, npc, npc.position()); // here it will be found again
                return;
            }
            if (places.all.remove(npc.getUUID()) != null) places.setDirty();
        });
        bus.addListener((LivingDeathEvent e) -> {
            if (!(e.getEntity() instanceof NpcEntity npc) || !(npc.level() instanceof ServerLevel level)) return;
            if (!npc.shouldBeSaved() || npc.npcId().isEmpty()) return;
            NpcPlaces places = get(level.getServer());
            ResourceLocation id = npc.npcId().get();
            NpcEntity.Spot f = npc.first();
            places.dead.put(id, f == null ? new Place(id, level.dimension(), npc.home()) : new Place(id, f.in(), f.at()));
            // one whom a story has put there was not there in the beginning
            if (MceServices.get().progress().world().made(npc)) places.guests.add(id);
            else places.guests.remove(id);
            places.setDirty();
        });
    }

    /** It has died, and no other one of its kind is in the world. */
    public static boolean dead(MinecraftServer server, ResourceLocation npc) {
        NpcPlaces places = get(server);
        return places.dead.containsKey(npc)
                && places.all.entrySet().stream()
                        .noneMatch(e -> e.getValue().npc.equals(npc) && stays(server, e.getKey(), e.getValue()));
    }

    /** A story begins again: whoever has died in it lives where they lived. */
    public static void alive(MinecraftServer server, String story) {
        NpcPlaces places = get(server);
        for (Place p : java.util.List.copyOf(places.dead.values())) {
            if (!p.npc.getNamespace().equals(story)) continue;
            boolean missing = dead(server, p.npc) && !places.guests.remove(p.npc);
            places.dead.remove(p.npc);
            places.setDirty();
            ServerLevel level = server.getLevel(p.in);
            if (missing && level != null)
                MceServices.get()
                        .npcs()
                        .reach()
                        .then(
                                java.util.List.of(new Reach.Spot(level, p.at)),
                                () -> MceServices.get().npcs().spawn(level, p.npc, p.at, 0));
        }
    }

    /** Who has died. */
    public static Set<ResourceLocation> dead(MinecraftServer server) {
        return Set.copyOf(get(server).dead.keySet());
    }

    /** Whoever has died is not meant to be there. */
    public static void forgetDead(MinecraftServer server) {
        NpcPlaces places = get(server);
        places.dead.clear();
        places.guests.clear();
        places.setDirty();
    }

    public static Set<UUID> everybody(MinecraftServer server) {
        return Set.copyOf(get(server).all.keySet());
    }

    /** It lives somewhere else from now on. */
    static void moved(NpcEntity npc) {
        if (npc.level() instanceof ServerLevel level) get(level.getServer()).at(level, npc, npc.home());
    }

    private void at(ServerLevel level, NpcEntity npc, Vec3 at) {
        Place was = all.get(npc.getUUID());
        if (was == null || was.at.distanceToSqr(at) < 0.01 && was.in == level.dimension()) return;
        all.put(npc.getUUID(), new Place(was.npc, level.dimension(), at));
        setDirty();
    }

    /** Those of them who stand where nobody is are loaded for a moment, so that they hear of what has changed. */
    public static void wake(MinecraftServer server, Set<UUID> who) {
        NpcPlaces places = get(server);
        for (UUID id : who) {
            Place at = places.all.get(id);
            ServerLevel level = at == null ? null : server.getLevel(at.in);
            if (level != null && level.getEntity(id) == null) Reach.hold(level, at.at);
        }
    }

    /**
     * Those who do something over and over and would come by here now, but were last seen where nobody is (D221): they
     * are loaded for a moment and find out themselves where they would be.
     */
    public static void rounds(MinecraftServer server) {
        var npcs = MceServices.get().stories().current().npcs();
        for (var e : get(server).all.entrySet()) {
            Place p = e.getValue();
            var def = npcs.get(p.npc);
            ServerLevel level = def == null || def.routine().isEmpty() ? null : server.getLevel(p.in);
            if (level == null || level.players().isEmpty()) continue;
            var who = level.getEntity(e.getKey());
            Vec3 at = who == null ? p.at : who.position();
            if (who != null && level.isPositionEntityTicking(who.blockPosition())) continue;
            var r = def.routine().get();
            boolean near = r.steps().stream()
                    .flatMap(s -> s.pos().stream())
                    .map(v -> NpcRound.place(level, r, v, at))
                    .anyMatch(v -> v != null && level.players().stream().anyMatch(x -> x.position().distanceTo(v) < 64));
            if (near) Reach.hold(level, at);
        }
    }

    /** One who stands where nobody is, as soon as it is there; false when it is nowhere. */
    public static boolean fetch(MinecraftServer server, UUID who, java.util.function.Consumer<NpcEntity> then) {
        Place at = get(server).all.get(who);
        ServerLevel level = at == null ? null : server.getLevel(at.in);
        if (level == null) return false;
        MceServices.get().npcs().reach().then(java.util.List.of(new Reach.Spot(level, at.at)), () -> {
            if (level.getEntity(who) instanceof NpcEntity npc) then.accept(npc);
        });
        return true;
    }

    /** One of the characters of this world: the nearest one with this id, loaded or not. */
    public record Far(UUID who, ServerLevel level, Vec3 at) {}

    public static Optional<Far> far(ServerPlayer p, ResourceLocation npc) {
        NpcPlaces places = get(p.server);
        return places.nearest(p, npc).flatMap(who -> {
            Place at = places.all.get(who);
            return Optional.ofNullable(p.server.getLevel(at.in)).map(l -> new Far(who, l, at.at));
        });
    }

    /** True: it was taken away and does not come back. */
    private boolean comes(ServerLevel level, NpcEntity npc, boolean fromDisk) {
        if (gone.remove(npc.getUUID())) {
            setDirty();
            return true;
        }
        var begins = dev.mce.runtime.save.Beginning.get(level.getServer());
        // put there just now, by a command or with a building: nothing of an earlier time
        if (!fromDisk && npc.begun() < begins.turn()) npc.begins(begins.turn(), npc.now());
        if (npc.shouldBeSaved() && !begins.knows(npc)) {
            all.remove(npc.getUUID());
            setDirty();
            level.getServer().execute(() -> begins.renew(level, npc));
            return true;
        }
        npc.npcId().ifPresent(id -> {
            all.put(npc.getUUID(), new Place(id, level.dimension(), npc.home()));
            if (npc.isAlive() && npc.shouldBeSaved()) dead.remove(id);
            setDirty();
        });
        return false;
    }

    /** Actors of scenes and passers-by do not stand anywhere. */
    private static boolean stays(MinecraftServer server, UUID who, Place p) {
        ServerLevel level = server.getLevel(p.in);
        return level != null && (!(level.getEntity(who) instanceof NpcEntity n) || n.shouldBeSaved());
    }

    public static JsonArray list(MinecraftServer server) {
        JsonArray out = new JsonArray();
        get(server).all.forEach((who, p) -> {
            if (!stays(server, who, p)) return;
            JsonObject o = new JsonObject();
            o.addProperty("id", p.npc.toString());
            o.addProperty("who", who.toString());
            o.addProperty("in", p.in.location().toString());
            o.addProperty("x", p.at.x);
            o.addProperty("y", p.at.y);
            o.addProperty("z", p.at.z);
            out.add(o);
        });
        return out;
    }

    Optional<UUID> nearest(ServerPlayer p, ResourceLocation npc) {
        return all.entrySet().stream()
                .filter(e -> e.getValue().npc.equals(npc) && stays(p.server, e.getKey(), e.getValue()))
                .min(Comparator.comparingDouble(
                        e -> e.getValue().in == p.level().dimension()
                                ? e.getValue().at.distanceToSqr(p.position())
                                : Double.MAX_VALUE))
                .map(Map.Entry::getKey);
    }

    /** All of these characters leave the world; the answer brings them back with {@link #again}. */
    public static JsonArray clear(MinecraftServer server, java.util.function.Predicate<ResourceLocation> which) {
        JsonArray out = new JsonArray();
        NpcPlaces places = get(server);
        for (var e : list(server)) {
            JsonObject o = e.getAsJsonObject();
            if (!which.test(ResourceLocation.parse(o.get("id").getAsString()))) continue;
            places.take(server, UUID.fromString(o.get("who").getAsString()));
            out.add(o);
        }
        if (places.dead.keySet().removeIf(which)) places.setDirty();
        return out;
    }

    /** They stand again where they stood. */
    public static void again(MinecraftServer server, JsonArray all) {
        for (var e : all) {
            JsonObject o = e.getAsJsonObject();
            ResourceLocation in = ResourceLocation.parse(o.get("in").getAsString());
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, in));
            if (level == null) continue;
            ResourceLocation npc = ResourceLocation.parse(o.get("id").getAsString());
            Vec3 at = new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
            var npcs = MceServices.get().npcs();
            npcs.reach().then(java.util.List.of(new Reach.Spot(level, at)), () -> npcs.spawn(level, npc, at, 0));
        }
    }

    /** It leaves the world, also when nobody is near it. */
    public static void leave(MinecraftServer server, UUID who) {
        get(server).take(server, who);
    }

    private void take(MinecraftServer server, UUID who) {
        take(server, who, (in, at) -> {});
    }

    /** @param was hears where it stood */
    void take(MinecraftServer server, UUID who, BiConsumer<ResourceKey<Level>, Vec3> was) {
        Place p = all.remove(who);
        setDirty();
        if (p == null) return;
        was.accept(p.in, p.at);
        ServerLevel level = server.getLevel(p.in);
        if (level != null && level.getEntity(who) instanceof NpcEntity npc) npc.discard();
        else gone.add(who);
    }

    /**
     * Puts a character somewhere, or takes it away.
     *
     * @param how {@code move}: the nearest one goes there, {@code more}: one more of them, {@code away}: the nearest
     *     one leaves the world
     * @param at three numbers, may be left out for {@code away}
     */
    public static String put(ServerPlayer p, ResourceLocation npc, String how, String at) {
        NpcPlaces places = get(p.server);
        MceServices.get().progress().world().placed(npc);
        if (!how.equals("more")) places.nearest(p, npc).ifPresent(who -> places.take(p.server, who));
        if (how.equals("away")) return "mce.editor.stands.gone";
        String[] n = at.split(" ");
        Vec3 to = new Vec3(Double.parseDouble(n[0]), Double.parseDouble(n[1]), Double.parseDouble(n[2]));
        stand(p, npc, to);
        return "mce.editor.stands.put";
    }

    /** The one there is moves there, or one appears. */
    public static void put(ServerPlayer p, ResourceLocation npc, Vec3 to, float yaw) {
        NpcPlaces places = get(p.server);
        places.nearest(p, npc).ifPresent(who -> places.take(p.server, who));
        MceServices.get().npcs().spawn(p.serverLevel(), npc, to, yaw);
    }

    /** It looks at whoever put it there. */
    private static void stand(ServerPlayer p, ResourceLocation npc, Vec3 to) {
        Vec3 way = p.position().subtract(to);
        float yaw = way.horizontalDistance() < 0.3
                ? p.getYRot()
                : (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        MceServices.get().npcs().spawn(p.serverLevel(), npc, to, yaw);
    }

    /** To see a character the author goes to it; one that stands nowhere is put before them. */
    public static void meet(ServerPlayer p, ResourceLocation npc) {
        NpcPlaces places = get(p.server);
        Optional<UUID> who = places.nearest(p, npc);
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot()).scale(3);
        if (who.isEmpty()) {
            stand(p, npc, p.position().add(look));
            return;
        }
        Place at = places.all.get(who.get());
        ServerLevel level = p.server.getLevel(at.in);
        if (level == null || level == p.level() && at.at.distanceTo(p.position()) < 20) return;
        p.teleportTo(level, at.at.x - look.x, at.at.y, at.at.z - look.z, p.getYRot(), 0);
    }

    // --- the file ---

    private static NpcPlaces load(CompoundTag tag, HolderLookup.Provider registries) {
        NpcPlaces out = new NpcPlaces();
        for (Tag t : tag.getList("npcs", Tag.TAG_COMPOUND))
            Place.read((CompoundTag) t).ifPresent(p -> out.all.put(((CompoundTag) t).getUUID("who"), p));
        for (Tag t : tag.getList("dead", Tag.TAG_COMPOUND))
            Place.read((CompoundTag) t).ifPresent(p -> out.dead.put(p.npc, p));
        for (String id : tag.getString("guests").split(" ")) if (!id.isEmpty()) out.guests.add(ResourceLocation.parse(id));
        for (Tag t : tag.getList("gone", Tag.TAG_COMPOUND)) out.gone.add(((CompoundTag) t).getUUID("who"));
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag npcs = new ListTag(), away = new ListTag();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        all.forEach((who, p) -> {
            if (server != null && !stays(server, who, p)) return;
            CompoundTag n = p.write();
            n.putUUID("who", who);
            npcs.add(n);
        });
        ListTag fallen = new ListTag();
        dead.values().forEach(p -> fallen.add(p.write()));
        tag.put("dead", fallen);
        tag.putString("guests", String.join(" ", guests.stream().map(ResourceLocation::toString).toList()));
        for (UUID who : gone) {
            CompoundTag n = new CompoundTag();
            n.putUUID("who", who);
            away.add(n);
        }
        tag.put("npcs", npcs);
        tag.put("gone", away);
        return tag;
    }
}
