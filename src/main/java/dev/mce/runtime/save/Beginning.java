package dev.mce.runtime.save;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.power.Powers;
import dev.mce.runtime.scene.Movers;
import dev.mce.data.StoryRegistry;
import dev.mce.runtime.story.StoryWorld;
import dev.mce.runtime.terrain.Rifts;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

/**
 * The beginning of a game (D290). Its author plays it in the world they build; whoever gets the game begins as if nobody
 * had ever been there. A copied world has a mark and is put to its beginning before the first player comes in.
 */
public final class Beginning extends SavedData {
    private static final String NAME = "mce_begin", FRESH = "mce_new";
    /** Lies in a copied world until it has been opened once. */
    public static final String MARK = "begin.json";
    private static final short FOREVER = -32768;

    /** At which hour a game begins, and whether the sky is clear then. */
    public enum Hour {
        MORNING(0),
        NOON(6000),
        EVENING(12000),
        NIGHT(18000),
        /** As it is in the world of the author, with its weather. */
        SAME(-1);

        final int ticks;

        Hour(int ticks) {
            this.ticks = ticks;
        }
    }

    private Hour hour = Hour.MORNING;
    /** What players have broken and placed comes back as well; not so for an author who builds like a player. */
    private boolean hands = true;
    /** One letter for each time: {@code n} it began anew, {@code k} all was left as it was. Characters catch up with it. */
    private String turns = "";
    /** Where characters stood before a story sent them away, for those of an older version who do not know it. */
    private final Map<UUID, Vec3> stood = new HashMap<>();

    public static Beginning get(MinecraftServer server) {
        return server.overworld()
                .getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(Beginning::new, Beginning::load), NAME);
    }

    public static void listen(IEventBus bus) {
        bus.addListener((ServerStartedEvent e) -> {
            Path mark = e.getServer().getWorldPath(LevelResource.ROOT).resolve("mce").resolve(MARK);
            if (Files.isRegularFile(mark)) {
                anew(e.getServer());
                try {
                    Files.delete(mark);
                } catch (IOException x) {
                    LoggerFactory.getLogger("MCE/Save").error("The world would begin anew once more", x);
                }
            } else Played.get(e.getServer()).resume(e.getServer());
        });
        bus.addListener(Beginning::joins);
    }

    /** Puts the mark into a world that is not open. */
    public static void mark(Path world) throws IOException {
        Files.createDirectories(world.resolve("mce"));
        Files.writeString(world.resolve("mce").resolve(MARK), "{}");
    }

    // --- what an author sees and sets ---

    public Hour hour() {
        return hour;
    }

    public void hour(Hour to) {
        hour = to;
        setDirty();
    }

    public boolean hands() {
        return hands;
    }

    public void hands(boolean back) {
        hands = back;
        setDirty();
    }

    /** What has changed in the world since it was built. */
    public record Changes(int people, int blocks, int byHand, int things, boolean full) {
        public boolean none() {
            return people + blocks + byHand + things == 0;
        }
    }

    public static Changes changes(MinecraftServer server) {
        StoryWorld world = MceServices.get().progress().world();
        Played p = Played.get(server);
        return new Changes(
                world.people() + NpcPlaces.dead(server).size(),
                world.changed() + p.blocks(false),
                p.blocks(true),
                world.things() + p.beings(),
                p.full());
    }

    // --- it begins ---

    /** Everything is as it was meant; whoever plays now keeps only what they carry. */
    public static void anew(MinecraftServer server) {
        MceServices mce = MceServices.get();
        Beginning b = get(server);
        StoryWorld world = mce.progress().world();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) mce.dialogues().stop(p);
        mce.scenes().stopAll(id -> true);
        b.stood.putAll(world.stood());
        Set<String> stories = stories(mce, world);
        NpcPlaces.dead(server).forEach(id -> stories.add(id.getNamespace()));
        for (String s : stories) {
            Movers.forget(server, s);
            Rifts.forget(server, s);
            Powers.forget(server, s);
        }
        dev.mce.runtime.play.Worlds.begins(server);
        Played.get(server).back(server, b.hands);
        for (String s : stories) world.restore(server, s);
        world.begun();
        forget(mce, server);
        b.turns += "n";
        b.setDirty();
        for (ServerLevel level : server.getAllLevels())
            for (Entity e : List.copyOf(all(level)))
                if (e instanceof NpcEntity npc && npc.shouldBeSaved()) b.renew(level, npc);
                else if (litter(e)) e.discard();
        NpcPlaces.wake(server, NpcPlaces.everybody(server));
        if (b.hour != Hour.SAME) {
            server.overworld().setDayTime(b.hour.ticks);
            server.overworld().setWeatherParameters(12000, 0, false, false);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) StorySave.tell(mce, p);
        LoggerFactory.getLogger("MCE/Save").info("The world begins anew: {}", stories);
    }

    /** As it is now, so it is meant: characters stay where they are, open doors stay open. */
    public static void keep(MinecraftServer server) {
        Beginning b = get(server);
        MceServices.get().progress().world().keep();
        Played.get(server).keep();
        NpcPlaces.forgetDead(server);
        b.stood.clear();
        b.turns += "k";
        b.setDirty();
        for (ServerLevel level : server.getAllLevels())
            for (Entity e : all(level)) if (e instanceof NpcEntity npc) npc.begins(b.turns.length(), npc.now());
    }

    private static List<Entity> all(ServerLevel level) {
        List<Entity> out = new java.util.ArrayList<>();
        level.getAllEntities().forEach(out::add);
        return out;
    }

    private static Set<String> stories(MceServices mce, StoryWorld world) {
        StoryRegistry r = mce.stories().current();
        Set<String> out = new TreeSet<>(world.stories());
        Stream.of(r.projects(), r.dialogues(), r.quests(), r.scenes(), r.npcs(), r.triggers())
                .forEach(m -> m.keySet().forEach(id -> out.add(id.getNamespace())));
        return out;
    }

    /** Nobody has done anything yet. What still has to go from the land stays known. */
    private static void forget(MceServices mce, MinecraftServer server) {
        JsonObject to = new JsonObject(), progress = StorySave.now(mce).getAsJsonObject("progress");
        for (String s : List.of("variables", "quests", "triggers", "acquaintances", "picked", "notes")) to.add(s, new JsonObject());
        for (Map.Entry<String, JsonElement> e : progress.entrySet())
            if (!e.getKey().equals("world")) e.setValue(e.getValue().isJsonArray() ? new JsonArray() : new JsonObject());
        to.add("progress", progress);
        StorySave.back(mce, server, to);
        mce.triggers().clear();
        dev.mce.runtime.story.StoryOpen.clear();
    }

    // --- characters ---

    /** @return false when it is one of an earlier time: then another one like it comes to where it began */
    public boolean knows(NpcEntity npc) {
        for (int i = npc.begun(); i < turns.length(); i++) {
            if (turns.charAt(i) == 'n') return false;
            npc.begins(i + 1, npc.now());
        }
        npc.begins(turns.length(), null);
        return true;
    }

    public int turn() {
        return turns.length();
    }

    /** A new one takes its place, so nothing that has happened to it is left. */
    public void renew(ServerLevel level, NpcEntity npc) {
        knows(npc);
        Vec3 was = stood.remove(npc.getUUID());
        setDirty();
        NpcEntity.Spot known = npc.first(), to = known != null ? known : was == null ? npc.now() : new NpcEntity.Spot(level.dimension(), was, npc.getYRot());
        ServerLevel in = level.getServer().getLevel(to.in());
        if (in == null || npc.npcId().isEmpty()) return;
        var id = npc.npcId().get();
        var tags = Set.copyOf(npc.getTags());
        var name = npc.getCustomName();
        if (npc.isAddedToLevel()) npc.discard();
        var npcs = MceServices.get().npcs();
        npcs.reach().then(List.of(new Reach.Spot(in, to.at())), () -> {
            NpcEntity now = npcs.spawn(in, id, to.at(), to.yaw());
            tags.forEach(now::addTag);
            now.setCustomName(name);
        });
    }

    // --- what lies around ---

    private static boolean litter(Entity e) {
        if (MceServices.get().progress().world().made(e)) return false; // it goes with its story
        if (e instanceof ItemEntity i) return i.getAge() != FOREVER;
        return e instanceof ExperienceOrb || e instanceof AbstractArrow;
    }

    private static void joins(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || e.isCanceled() || !litter(e.getEntity())) return;
        int turn = get(level.getServer()).turns.lastIndexOf('n') + 1;
        CompoundTag own = e.getEntity().getPersistentData();
        if (!e.loadedFromDisk()) {
            if (turn > 0) own.putInt(FRESH, turn);
        } else if (own.getInt(FRESH) < turn) e.setCanceled(true);
    }

    // --- the file ---

    private static Beginning load(CompoundTag tag, HolderLookup.Provider registries) {
        Beginning out = new Beginning();
        for (Hour h : Hour.values()) if (h.name().equals(tag.getString("hour"))) out.hour = h;
        out.hands = !tag.contains("hands") || tag.getBoolean("hands");
        out.turns = tag.getString("turns");
        CompoundTag all = tag.getCompound("stood");
        for (String id : all.getAllKeys()) {
            CompoundTag v = all.getCompound(id);
            out.stood.put(UUID.fromString(id), new Vec3(v.getDouble("x"), v.getDouble("y"), v.getDouble("z")));
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("hour", hour.name());
        tag.putBoolean("hands", hands);
        tag.putString("turns", turns);
        CompoundTag all = new CompoundTag();
        stood.forEach((id, v) -> {
            CompoundTag c = new CompoundTag();
            c.putDouble("x", v.x);
            c.putDouble("y", v.y);
            c.putDouble("z", v.z);
            all.put(id.toString(), c);
        });
        tag.put("stood", all);
        return tag;
    }
}
