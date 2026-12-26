package dev.mce.runtime.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.runtime.net.ScenePayloads.How;
import dev.mce.runtime.save.Kept;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * An author goes back in time (D189): in a scene by seconds, after it to its beginning, and to the moments before the
 * last scenes, talks and events. The stories, the things of the players, characters and blocks become what they were.
 */
public final class Rewind {
    /** Ticks of one step, and of one while the scene stands still. */
    static final int STEP = 100, SMALL = 20;
    /** So many moments are kept for an author. */
    private static final int MOST = 16;
    /** Where the author walked is noted so often; so long before a moment they stand after going back. */
    private static final int EVERY = 10, WALK = 60;
    /** What begins right after something else belongs to it; the same thing over and over is kept once. */
    private static final int SAME = 10, REPEATS = 200;
    /** An author who presses "from the beginning" right at the beginning wants the scene before it. */
    private static final int BEGUN = 30;

    private record Walked(ResourceKey<Level> in, Vec3 at, float yaw, float pitch) {}

    /** @param kind {@code scene}, {@code dialogue} or {@code trigger} @param worlds how many scenes were over then */
    record Point(int id, String kind, ResourceLocation what, long at, Kept all, int worlds, Walked from) {}

    /** A scene that is over. */
    record Over(ResourceLocation scene, Kept all, int worlds, List<UUID> viewers, boolean away, int from, Point before, Over earlier) {}

    /** A piece of a scene in which the story stays the same, from {@code since} to {@code until}. */
    static final class Moment {
        private final Kept all;
        private final WorldState.Kept world;
        private final int since;
        private final String checkpoint;
        private int until;

        private Moment(Kept all, WorldState.Kept world, int since, String checkpoint) {
            this.all = all;
            this.world = world;
            this.since = since;
            this.checkpoint = checkpoint;
        }
    }

    private static final class Mine {
        private final Deque<Point> points = new ArrayDeque<>();
        private final Deque<Walked> walked = new ArrayDeque<>();
        private Over over;
    }

    private final SceneDirector director;
    private final Map<UUID, Mine> all = new HashMap<>();
    /** What the scenes that are over have changed in the world. */
    private final List<WorldState> worlds = new ArrayList<>();

    private int next;
    private boolean going;

    Rewind(SceneDirector director) {
        this.director = director;
    }

    public static boolean may(ServerPlayer p) {
        return p.hasPermissions(2);
    }

    void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!may(p) || director.watching(p.getUUID()).isPresent()) continue;
            Deque<Walked> w = mine(p).walked;
            w.add(new Walked(p.level().dimension(), p.position(), p.getYRot(), p.getXRot()));
            if (w.size() > WALK / EVERY) w.poll();
        }
    }

    private Mine mine(ServerPlayer p) {
        return all.computeIfAbsent(p.getUUID(), k -> new Mine());
    }

    /** Something of the story is about to begin for this player. */
    public void point(ServerPlayer p, String kind, ResourceLocation what) {
        if (going || !may(p) || director.watching(p.getUUID()).isPresent()) return;
        Mine m = mine(p);
        long now = p.server.getTickCount();
        Point last = m.points.peekLast();
        if (last != null && now - last.at <= SAME) {
            m.points.pollLast();
            m.points.add(new Point(last.id, kind, what, last.at, last.all, last.worlds, last.from));
            return;
        }
        if (last != null && last.kind.equals(kind) && last.what.equals(what)) {
            if (now - last.at < REPEATS) return;
            m.points.pollLast();
        }
        m.points.add(new Point(++next, kind, what, now, Kept.of(p.server, List.of(p)), worlds.size(), m.walked.peek()));
        if (m.points.size() > MOST) m.points.poll();
    }

    // --- a scene ---

    /** Before its first key. */
    void begins(SceneInstance s, ServerPlayer origin) {
        List<ServerPlayer> viewers = director.online(s).toList();
        if (viewers.stream().noneMatch(Rewind::may)) return;
        s.past.add(new Moment(Kept.of(origin.server, viewers), s.world.keep(), s.from - 1, null));
        if (!going) s.before = may(origin) ? mine(origin).points.peekLast() : null;
    }

    /** The story has changed in a scene, or its clock went somewhere else. @param before the last moment without it */
    void changed(SceneInstance s, int before) {
        if (s.past.isEmpty()) return;
        List<ServerPlayer> viewers = director.online(s).toList();
        if (viewers.isEmpty()) return;
        s.past.getLast().until = before;
        s.past.add(new Moment(Kept.of(viewers.getFirst().server, viewers), s.world.keep(), s.clock.tick(), s.checkpoint));
    }

    void over(SceneInstance s) {
        if (s.world.touched()) worlds.add(s.world);
        if (s.past.isEmpty()) return;
        int was = worlds.size() - (s.world.touched() ? 1 : 0);
        s.over = new Over(s.sceneId, s.past.getFirst().all, was, List.copyOf(s.viewers), director.online(s).anyMatch(Trips::away), s.from, s.before, s.earlier);
        director.online(s).filter(Rewind::may).forEach(p -> mine(p).over = s.over);
    }

    public void wind(ServerPlayer p, How how) {
        if (!may(p) || p.isDeadOrDying()) return;
        SceneInstance s = director.watching(p.getUUID()).orElse(null);
        if (s == null) {
            Over o = mine(p).over;
            if (how == How.AGAIN && o != null) again(p, o);
            if (how == How.BACK && o != null && o.before != null) go(p, o.before);
            return;
        }
        if (s.past.isEmpty()) return;
        switch (how) {
            case EDIT -> {
                director.stop(p);
                Over o = mine(p).over;
                if (o == null) return;
                if (o.before != null) go(p, o.before);
                else {
                    undo(o.worlds);
                    if (o.away) Trips.remember(p);
                    o.all.back(p.server);
                    Trips.now(p);
                }
                mine(p).over = o; // so that it can be looked at again after a change
            }
            case HOLD -> {
                s.held = !s.held;
                director.sync(s, false, dev.mce.runtime.net.ScenePayloads.Clock.GOING);
            }
            case ON -> director.forward(s, s.held ? SMALL : STEP);
            case BACK -> back(s, s.held ? SMALL : STEP);
            case AGAIN -> {
                if (s.clock.tick() - s.from < BEGUN && s.earlier != null) {
                    Over o = s.earlier;
                    director.stop(p);
                    again(p, o);
                } else seek(s, 0, s.from - 1);
            }
        }
    }

    private void back(SceneInstance s, int ticks) {
        int i = s.past.size() - 1, end = s.clock.tick(), left = ticks;
        while (i > 0 && end - s.past.get(i).since < left) {
            left -= Math.max(0, end - s.past.get(i).since);
            end = s.past.get(--i).until;
        }
        seek(s, i, Math.max(s.past.get(i).since, end - left));
    }

    private void seek(SceneInstance s, int i, int to) {
        Moment m = s.past.get(i);
        List<ServerPlayer> viewers = director.online(s).toList();
        MinecraftServer server = viewers.getFirst().server;
        if (i < s.past.size() - 1 || to < s.from) {
            if (s.paused) viewers.forEach(p -> MceServices.get().dialogues().stop(p));
            s.paused = false;
            s.past.subList(i + 1, s.past.size()).clear();
            s.world.back(m.world);
            m.all.back(server);
            s.checkpoint = m.checkpoint;
        }
        director.place(s, to);
    }

    // --- after it ---

    private void again(ServerPlayer p, Over o) {
        MinecraftServer server = p.server;
        List<ServerPlayer> viewers = new ArrayList<>(o.viewers.stream()
                .map(server.getPlayerList()::getPlayer)
                .filter(Objects::nonNull)
                .toList());
        viewers.forEach(v -> {
            director.stop(v);
            MceServices.get().dialogues().stop(v);
        });
        undo(o.worlds);
        if (o.away) viewers.forEach(Trips::remember); // it brings them back from there again
        o.all.back(server);
        going = true;
        try {
            director.start(o.scene, p, viewers, o.from);
            director.watching(p.getUUID()).ifPresent(s -> {
                s.before = o.before;
                s.earlier = o.earlier;
            });
        } finally {
            going = false;
        }
    }

    private void undo(int to) {
        while (worlds.size() > to) worlds.removeLast().restore();
    }

    private void go(ServerPlayer p, Point to) {
        director.stop(p);
        MceServices.get().dialogues().stop(p);
        undo(to.worlds);
        to.all.back(p.server);
        Walked w = to.from;
        if (w != null && w.in == p.level().dimension() && w.at.distanceTo(p.position()) < WALK)
            p.teleportTo(p.serverLevel(), w.at.x, w.at.y, w.at.z, w.yaw, w.pitch);
        Mine m = mine(p);
        m.over = null;
        m.walked.clear();
        if (m.points.contains(to)) while (m.points.peekLast() != to) m.points.pollLast();
        p.displayClientMessage(Component.translatable("mce.rewind.done"), true);
    }

    /** One of {@link #list}; false when it is not kept any more. */
    public boolean go(ServerPlayer p, int id) {
        for (Point x : mine(p).points)
            if (x.id == id && may(p)) {
                go(p, x);
                return true;
            }
        return false;
    }

    /** What the author can go back to, the last one first. */
    public JsonArray list(ServerPlayer p) {
        JsonArray out = new JsonArray();
        mine(p).points.descendingIterator().forEachRemaining(x -> {
            JsonObject o = new JsonObject();
            o.addProperty("n", x.id);
            o.addProperty("kind", x.kind);
            o.addProperty("id", x.what.toString());
            o.addProperty("ago", (p.server.getTickCount() - x.at) / 200 * 10);
            out.add(o);
        });
        return out;
    }

    void clear() {
        all.clear();
        worlds.clear();
    }
}
