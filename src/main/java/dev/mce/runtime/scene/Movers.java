package dev.mce.runtime.scene;

import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Mover;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryWorld;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.slf4j.LoggerFactory;

/** All buildings that go between places, for everybody in the world (D279); what is here is kept with it. */
public final class Movers extends SavedData {
    /** The namespace of the live scenes they go in. */
    public static final String SCENES = "mce_mover";

    private static final String NAME = "mce_movers";
    /** Nobody is nearer than that: one that goes by itself waits. */
    private static final double NEAR = 96;

    private final Map<String, Moving> all = new LinkedHashMap<>();

    private static Movers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Movers::new, Movers::read), NAME);
    }

    private static Movers read(CompoundTag tag, HolderLookup.Provider registries) {
        Movers m = new Movers();
        CompoundTag in = tag.getCompound("all");
        for (String key : in.getAllKeys())
            try {
                m.all.put(key, Moving.load(in.getCompound(key), key, registries));
            } catch (RuntimeException e) {
                LoggerFactory.getLogger("MCE/Scene").error("The moving building {} could not be read", key, e);
            }
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schemaVersion", 1);
        CompoundTag in = new CompoundTag();
        all.forEach((key, m) -> in.put(key, m.save()));
        tag.put("all", in);
        return tag;
    }

    // --- what the story says ---

    public static void run(ServerPlayer p, Mover a, String where) {
        Movers movers = get(p.server);
        String story = StoryWorld.story(where);
        if (!a.on()) movers.all.forEach((key, m) -> {
            if (key.startsWith(story + ":") && (a.called().isEmpty() || key.equals(story + ":" + a.called()))) m.off = true;
        });
        else if (a.whole()) movers.build(p, a, where, story);
        else movers.find(story, a.called()).ifPresentOrElse(m -> {
            m.off = false;
            movers.send(m, p, a.stop().orElseGet(m::next), a.then(), where);
        }, () -> {
            scenes().once.warn("no_mover", "no moving building '" + a.called() + "' (" + where + ")");
            Actions.run(p, a.then(), where);
        });
        movers.setDirty();
    }

    /** How those that are there are called. */
    public static List<String> names(MinecraftServer server) {
        return get(server).all.keySet().stream().map(k -> k.substring(k.indexOf(':') + 1)).filter(k -> !k.startsWith("@")).sorted().distinct().toList();
    }

    private java.util.Optional<Moving> find(String story, String name) {
        Moving own = all.get(story + ":" + name);
        return own != null ? java.util.Optional.of(own) : all.entrySet().stream()
                .filter(e -> e.getKey().endsWith(":" + name)).map(Map.Entry::getValue).findFirst();
    }

    private void build(ServerPlayer p, Mover a, String where, String story) {
        ServerLevel level = p.serverLevel();
        // without an anchor the places count from the player, along the world
        AnchorFrame frame = new AnchorFrame(p.getX(), p.getY(), p.getZ(), -90);
        if (a.anchor().isPresent()) {
            AnchorStore.Anchor at = AnchorStore.get(p.server).find(a.anchor().get()).orElse(null);
            if (at == null) {
                scenes().once.warn("anchor_missing", "a building moves from anchor '" + a.anchor().get() + "', not set (" + where + ")");
                return;
            }
            level = p.server.getLevel(at.dimension());
            frame = at.frame();
        }
        String key = story + ":" + (a.called().isEmpty() ? "@" + where : a.called());
        Moving m = all.get(key);
        if (m == null || !m.same(a, where, level.dimension(), frame)) {
            if (m != null) home(p.server, m);
            m = new Moving(a, where, level.dimension(), frame, key);
            m.look(level);
            all.put(key, m);
        }
        m.off = false;
        if (a.go() == Mover.Go.NOW) go(m, p, a.stop().orElseGet(m::next));
    }

    // --- it goes ---

    /** What the story has sent it for: it goes there even when it is on another way now. */
    record Errand(int stop, UUID who, List<Action> then, String where) {}

    private void send(Moving m, ServerPlayer p, int stop, List<Action> then, String where) {
        if (stop >= m.stops()) {
            scenes().once.warn("no_stop", "the building '" + m.what.called() + "' has no stop " + stop + " (" + where + ")");
            Actions.run(p, then, where); // a script that waits for it must not wait for ever
            return;
        }
        m.errand = new Errand(stop, p.getUUID(), then, where);
        if (m.to < 0) errand(p.server, m);
    }

    /** It goes on with its errand, or has done it. */
    private void errand(MinecraftServer server, Moving m) {
        Errand e = m.errand;
        ServerPlayer p = e == null ? null : server.getPlayerList().getPlayer(e.who);
        if (e == null) return;
        if (e.stop != m.at && p != null) {
            go(m, p, e.stop);
            if (m.to >= 0) return;
        }
        m.errand = null;
        if (p != null) Actions.run(p, e.then, e.where);
    }

    private void go(Moving m, ServerPlayer p, int stop) {
        ServerLevel level = p.server.getLevel(m.level);
        if (level == null || stop == m.at || stop < 0 || stop >= m.stops() || scenes().runs(m.scene)) return;
        if (!scenes().start(m.scene, m.way(stop), p, m.ground(level))) return;
        m.to = stop;
        m.caller = p.getUUID();
        MoverSounds.starts(level, m.what.sound(), m.room(m.at).getCenter());
        MinecraftServer server = p.server;
        scenes().then(m.scene, x -> there(server, m));
    }

    /**
     * Players move it with their hands (D283): it is on its way to the next stop as far as they have come.
     *
     * @param part 0 to 1
     * @param near whoever is there, for its first step
     */
    public static void drive(MinecraftServer server, String story, String name, double part, ServerPlayer near) {
        Movers movers = get(server);
        Moving m = movers.find(story, name).orElse(null);
        if (m == null) {
            scenes().once.warn("no_mover", "no moving building '" + name + "' for an effort in " + story);
            return;
        }
        if (m.to >= 0 && m.hands < 0) return; // it goes by itself now
        if (m.to < 0 && part > 0 && near != null) movers.go(m, near, m.next());
        if (m.to < 0) return;
        m.falls = false;
        movers.hands(m, part);
    }

    /** Nobody will bring it there any more. */
    public static void leave(MinecraftServer server, String story, String name) {
        get(server).find(story, name).ifPresent(m -> m.falls = m.to >= 0 && m.hands >= 0);
    }

    private void hands(Moving m, double part) {
        m.hands = part;
        if (part > 0) {
            scenes().drive(m.scene, part);
            return;
        }
        scenes().stopAll(m.scene::equals); // all is as it was
        m.to = -1;
        m.hands = -1;
        m.falls = false;
        m.lit = null;
    }

    private void there(MinecraftServer server, Moving m) {
        m.hands = -1;
        m.falls = false;
        m.at = m.to;
        m.to = -1;
        m.lit = null;
        m.rests = (int) (m.what.rests() * 20);
        setDirty();
        ServerLevel level = server.getLevel(m.level);
        AABB room = m.room(m.at);
        MoverSounds.ends(level, m.what.sound(), room.getCenter());
        var does = m.at == 0 ? m.what.back() : m.what.then();
        if (does.isEmpty()) {
            errand(server, m);
            return;
        }
        List<ServerPlayer> with = new ArrayList<>(level.getPlayers(p -> room.inflate(6).contains(p.position())));
        ServerPlayer caller = m.caller == null ? null : server.getPlayerList().getPlayer(m.caller);
        if (caller != null && !with.contains(caller)) with.add(caller);
        for (ServerPlayer p : with) Actions.run(p, does, m.where);
        errand(server, m);
    }

    public static void tick(MinecraftServer server) {
        Movers movers = get(server);
        for (Moving m : List.copyOf(movers.all.values())) {
            var flies = scenes().running().filter(s -> s.sceneId.equals(m.scene)).findFirst();
            if (flies.isPresent()) {
                if (m.falls) movers.hands(m, Math.max(0, m.hands - 1.0 / Math.max(1, flies.get().timeline.duration())));
                MoverSounds.goes(flies.get(), m.what.sound());
                continue;
            }
            ServerLevel level = server.getLevel(m.level);
            if (m.what.go() == Mover.Go.CALLED && level != null && m.pressed(level) && !m.off) {
                ServerPlayer near = near(level, m);
                if (near != null) movers.go(m, near, m.next());
                continue;
            }
            if (m.off || m.what.go() != Mover.Go.ALWAYS) continue;
            ServerPlayer near = level == null ? null : near(level, m);
            if (near == null || --m.rests > 0) continue;
            movers.go(m, near, m.next());
        }
    }

    private static ServerPlayer near(ServerLevel level, Moving m) {
        Vec3 at = m.room(m.at).getCenter();
        ServerPlayer best = null;
        for (ServerPlayer p : level.players()) {
            double far = p.position().distanceToSqr(at);
            boolean there = far < NEAR * NEAR;
            for (int i = 0; i < m.stops() && !there; i++) there = p.position().distanceToSqr(m.room(i).getCenter()) < NEAR * NEAR;
            if (there && (best == null || far < best.position().distanceToSqr(at))) best = p;
        }
        return best;
    }

    /** One of its blocks is pressed. */
    public static void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != InteractionHand.MAIN_HAND) return;
        Movers movers = get(p.server);
        for (Moving m : movers.all.values()) {
            if (m.off || m.what.go() == Mover.Go.NOW || m.level != p.level().dimension() || !m.calls(e.getPos())) continue;
            p.swing(InteractionHand.MAIN_HAND, true);
            movers.go(m, p, m.called(p.position()));
        }
    }

    // --- it is as it was ---

    /** Its first place has it again, at once. */
    private void home(MinecraftServer server, Moving m) {
        scenes().stopAll(m.scene::equals);
        ServerLevel level = server.getLevel(m.level);
        if (level == null || m.at == 0) return;
        List<BlockPos> touched = new ArrayList<>();
        for (int i = 0; i < m.stops(); i++) m.cells(i).forEach(c -> touched.add(c.immutable()));
        MceServices.get().progress().world().undo(level, touched);
        m.at = 0;
    }

    /** A story begins anew: what it moved comes back with its blocks. */
    public static void forget(MinecraftServer server, String story) {
        Movers movers = get(server);
        Map<String, Moving> gone = new HashMap<>();
        movers.all.forEach((key, m) -> {
            if (key.startsWith(story + ":")) gone.put(key, m);
        });
        gone.forEach((key, m) -> {
            scenes().stopAll(m.scene::equals);
            movers.all.remove(key);
        });
        if (!gone.isEmpty()) movers.setDirty();
    }

    /** For tests and commands: at which stop it is, or -1 while it goes or when there is none. */
    public static int at(MinecraftServer server, String key) {
        Moving m = get(server).all.get(key);
        return m == null || scenes().runs(m.scene) ? -1 : m.at;
    }

    private static SceneDirector scenes() {
        return MceServices.get().scenes();
    }
}
