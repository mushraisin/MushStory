package dev.mce.runtime.power;

import com.google.gson.JsonObject;
import dev.mce.data.model.Action;
import dev.mce.data.model.Dolls;
import dev.mce.data.model.Effort;
import dev.mce.data.model.Gun;
import dev.mce.data.model.Haunt;
import dev.mce.data.model.Loose;
import dev.mce.data.model.Power;
import dev.mce.data.model.Shove;
import dev.mce.data.model.Tape;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.slf4j.LoggerFactory;

/** All places where nothing weighs, rays and shields (D282). They go on whoever is there, and are on the disk with the world. */
public final class Powers extends SavedData {
    public static final String PART = "power";
    private static final String NAME = "mce_powers";
    /** From so far away they are seen. */
    private static final double FAR = 224;

    final List<OpenPower> all = new ArrayList<>();
    private int last;
    /** Things that had to go while nobody was near: they go as soon as they are loaded, by their world. */
    final Map<UUID, ResourceKey<Level>> ghosts = new HashMap<>();

    static Powers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Powers::new, Powers::read), NAME);
    }

    private static Powers read(CompoundTag tag, HolderLookup.Provider registries) {
        Powers r = new Powers();
        for (Tag t : tag.getList("all", Tag.TAG_COMPOUND))
            try {
                r.all.add(OpenPower.load(++r.last, (CompoundTag) t));
            } catch (RuntimeException e) {
                LoggerFactory.getLogger("MCE/Play").error("Something of the world could not be read", e);
            }
        for (Tag t : tag.getList("ghosts", Tag.TAG_COMPOUND)) {
            CompoundTag g = (CompoundTag) t;
            r.ghosts.put(g.getUUID("id"), ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(g.getString("level"))));
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schemaVersion", 1);
        ListTag in = new ListTag();
        all.forEach(r -> in.add(r.save()));
        tag.put("all", in);
        ListTag gone = new ListTag();
        ghosts.forEach((id, level) -> {
            CompoundTag g = new CompoundTag();
            g.putUUID("id", id);
            g.putString("level", level.location().toString());
            gone.add(g);
        });
        tag.put("ghosts", gone);
        return tag;
    }

    // --- what the story says ---

    /**
     * Begins one; when the same is there already, this player only joins.
     *
     * @return the number it is asked for by
     */
    public static int begin(ServerPlayer p, ServerLevel level, Power what, List<Vec3> places, float turn, String where) {
        Powers all = get(level.getServer());
        String story = StoryWorld.story(where);
        for (OpenPower o : List.copyOf(all.all)) {
            if (!o.what.type().equals(what.type()) || !o.what.name().equals(what.name()) || !StoryWorld.story(o.where).equals(story) || o.gone >= 0) continue;
            boolean same = o.what.equals(what) && o.level == level.dimension() && o.at.distanceToSqr(places.getFirst()) < 4 && !o.finished;
            if (same) {
                o.age = Math.min(o.age, o.comes()); // its time counts from now
                if (o.who.add(p.getUUID())) o.told.clear();
                all.setDirty();
                return o.id;
            }
            all.end(level.getServer(), o); // another one with the same name takes its place
        }
        OpenPower o = new OpenPower(++all.last, what, where, level.dimension(), places, turn);
        o.who.add(p.getUUID());
        all.all.add(o);
        all.setDirty();
        return o.id;
    }

    /** Those of a kind with this name go; without a name all of the kind in the story. */
    public static void end(MinecraftServer server, String story, Power like) {
        Powers all = get(server);
        for (OpenPower o : all.all)
            if (o.what.type().equals(like.type()) && StoryWorld.story(o.where).equals(story) && (like.called().isEmpty() || o.what.called().equals(like.called())))
                all.goes(server, o);
    }

    /** The number of one that is there, or -1. */
    public static int find(MinecraftServer server, String story, Power what) {
        return get(server).all.stream().filter(o -> o.what.equals(what) && StoryWorld.story(o.where).equals(story)).mapToInt(o -> o.id).findFirst().orElse(-1);
    }

    /** Still on its way: it comes, or it stays for a time of its own. */
    public static boolean waits(MinecraftServer server, int id) {
        return get(server).all.stream().anyMatch(o -> o.id == id && !o.finished && (o.what instanceof Effort && o.gone < 0 || o.what.lasts() > 0 && !(o.what instanceof Loose) || o.what instanceof Loose l && l.awaited() && o.gone < 0 || o.what instanceof Haunt h && h.every() == 0 && o.gone < 0 || !o.whole() && o.gone < 0));
    }

    /** One of a kind with this name still goes. */
    public static boolean going(MinecraftServer server, String story, Power like) {
        return get(server).all.stream().anyMatch(o -> o.gone >= 0 && o.what.type().equals(like.type()) && StoryWorld.story(o.where).equals(story));
    }

    /** A story begins anew. */
    public static void forget(MinecraftServer server, String story) {
        Powers all = get(server);
        for (OpenPower o : List.copyOf(all.all)) if (StoryWorld.story(o.where).equals(story)) all.end(server, o);
    }

    /** For tests: what is left of the strength of a shield, -1 when it is not there. */
    public static double strength(MinecraftServer server, String story, String name) {
        return get(server).all.stream()
                .filter(o -> o.gone < 0 && o.what.called().equals(name) && StoryWorld.story(o.where).equals(story))
                .mapToDouble(o -> o.left)
                .findFirst()
                .orElse(-1);
    }

    static List<OpenPower> ofStory(MinecraftServer server, String story) {
        return get(server).all.stream().filter(o -> StoryWorld.story(o.where).equals(story)).toList();
    }

    /** The number one of them has for the clients; -1 when it is not there. */
    public static int id(MinecraftServer server, String story, String name) {
        return get(server).all.stream()
                .filter(o -> o.gone < 0 && o.what.called().equals(name) && StoryWorld.story(o.where).equals(story))
                .mapToInt(o -> o.id)
                .findFirst()
                .orElse(-1);
    }

    // --- all the time ---

    public static void tick(MinecraftServer server) {
        Floating.sink(server);
        Powers all = get(server);
        if (!all.ghosts.isEmpty() && server.getTickCount() % 10 == 0) Loosen.sweep(server, all);
        if (all.all.isEmpty()) return;
        for (OpenPower o : List.copyOf(all.all)) {
            ServerLevel level = server.getLevel(o.level);
            if (level == null) continue;
            o.age++;
            o.quiet++;
            if (o.gone >= 0) o.gone++;
            else if (o.what.lasts() > 0 && (!o.finished || o.what instanceof Loose) && o.age > o.comes() + o.what.lasts() * 20) {
                all.goes(server, o);
                if (o.what instanceof Effort e) all.all(server, o, e.lost());
            }
            if (o.gone > OpenPower.GOES) {
                all.end(server, o);
                continue;
            }
            switch (o.what) {
                case Power.Weightless w -> Floating.tick(level, o, w);
                case Power.Ray r -> Rays.tick(level, o, r);
                case Power.Dome d -> Domes.tick(level, o, d);
                case Gun g -> Guns.tick(level, o, g);
                case Effort e -> Efforts.tick(level, o, e);
                case Haunt h -> Haunts.tick(level, o, h);
                case Tape t -> Tapes.tick(level, o, t);
                case Dolls d -> {} // each player sees their own
                case Loose l -> Loosen.tick(level, o, l);
                case Shove s -> {} // it is over at once
            }
            if (o.age % 5 == 1) all.tell(level, o);
        }
        all.setDirty();
    }

    private void goes(MinecraftServer server, OpenPower o) {
        if (o.gone >= 0) return;
        o.goes();
        if (server.getLevel(o.level) != null) leaves(server.getLevel(o.level), o);
        again(server, o);
        setDirty();
    }

    /** A shield has no strength left. */
    void breaks(ServerLevel level, OpenPower o, Power.Dome d) {
        if (o.gone >= 0) return;
        o.broken = true;
        goes(level.getServer(), o);
        all(level.getServer(), o, d.broken());
    }

    /** For all who have to do with it. */
    void all(MinecraftServer server, OpenPower o, List<Action> does) {
        for (UUID u : List.copyOf(o.who)) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null) Actions.run(p, does, o.where);
        }
    }

    /** What the client of a player says that they do. */
    public static void told(ServerPlayer p, JsonObject o) {
        if (p.isSpectator() || p.isDeadOrDying()) return;
        if (!o.has("id")) {
            Domes.struck(p, o);
            return;
        }
        int id = o.get("id").getAsInt();
        for (OpenPower x : List.copyOf(get(p.server).all)) {
            if (x.id != id || x.level != p.level().dimension()) continue;
            if (x.what instanceof Gun g && o.has("does")) Guns.told(p, x, g, o.get("does").getAsString());
            if (x.what instanceof Effort && o.has("hold")) Efforts.told(p, x, o.get("hold").getAsInt());
            if (x.what instanceof Loose l && o.has("grab")) Loosen.told(p, x, l, o);
            if (x.what instanceof Tape t && o.has("watch")) Tapes.told(p, x, t);
            if ((x.what instanceof Tape || x.what instanceof Dolls) && o.has("looked") && x.gone < 0 && near(p, x, 0) && x.served.add(p.getUUID())) Actions.run(p, x.what.then(), x.where);
        }
    }

    /** Nobody holds it any more. */
    private static void leaves(ServerLevel level, OpenPower o) {
        Guns.leave(level, o);
        Efforts.end(level, o);
        Haunts.end(level, o);
        Loosen.end(level, o);
    }

    /** At once. */
    private void end(MinecraftServer server, OpenPower o) {
        all.remove(o);
        setDirty();
        ServerLevel level = server.getLevel(o.level);
        if (level != null && o.what instanceof Power.Weightless) Floating.end(level, o);
        if (level != null) leaves(level, o);
        JsonObject j = new JsonObject();
        j.addProperty("id", o.id);
        o.told.values().forEach(p -> MceNetwork.send(p, new PlayPayloads.Told(PART, false, j.toString())));
    }

    /** Who is near hears of it, whoever has gone away forgets it. */
    private void tell(ServerLevel level, OpenPower o) {
        o.told.entrySet().removeIf(e -> {
            ServerPlayer p = e.getValue();
            if (level.getServer().getPlayerList().getPlayer(e.getKey()) != p) return true; // gone, or born again
            if (p.level() == level && near(p, o, 32)) return false;
            JsonObject j = new JsonObject();
            j.addProperty("id", o.id);
            MceNetwork.send(p, new PlayPayloads.Told(PART, false, j.toString()));
            return true;
        });
        String seen = null;
        for (ServerPlayer p : level.players()) {
            if (o.told.get(p.getUUID()) == p || !near(p, o, 0)) continue;
            if (seen == null) seen = o.seen().toString();
            MceNetwork.send(p, new PlayPayloads.Told(PART, true, seen));
            o.told.put(p.getUUID(), p);
        }
    }

    private static boolean near(ServerPlayer p, OpenPower o, double more) {
        if (o.what instanceof Power.Weightless w && w.self()) return true;
        double far = FAR + o.what.reach() + more;
        return p.position().distanceToSqr(o.at) < far * far || p.position().distanceToSqr(o.from) < far * far;
    }

    /** Something has changed: all who see it are told anew. */
    private void again(MinecraftServer server, OpenPower o) {
        send(o, o.seen());
    }

    /** It has done all it was there for. */
    static void over(MinecraftServer server, OpenPower o) {
        get(server).goes(server, o);
    }

    static void send(ServerPlayer p, JsonObject news) {
        MceNetwork.send(p, new PlayPayloads.Told(PART, true, news.toString()));
    }

    /** News about one for all who see it. */
    static void send(OpenPower o, JsonObject news) {
        var told = new PlayPayloads.Told(PART, true, news.toString());
        o.told.values().forEach(p -> MceNetwork.send(p, told));
    }

    /** Whoever comes into it is asked once. */
    static void meets(OpenPower o, ServerPlayer p, boolean in, List<Action> does) {
        if (!in) o.in.remove(p.getUUID());
        else if (o.in.add(p.getUUID()) && !does.isEmpty()) Actions.run(p, does, o.where);
    }
}
