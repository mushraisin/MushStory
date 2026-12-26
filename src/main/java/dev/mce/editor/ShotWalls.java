package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Looks along the way of the camera in each shot for blocks it goes into (D188): nobody notices that on a small picture,
 * and in the scene the screen is full of a wall. A few shots at a time, again when a shot or the time has changed.
 */
final class ShotWalls {
    /** Half of the room a camera needs: what is nearer than that is cut open. */
    private static final double ROOM = 0.22;
    /** How far a shot is moved at most to be free again. */
    private static final int FAR = 24;

    private static final double STEP = 0.25;
    /** So many blocks before the camera should be free after it was moved. */
    private static final double BEFORE = 2.5;

    /** @param from,till the first and the last tick in blocks; from is less than 0 when all is well */
    record Wall(int sum, long at, int from, int till) {
        boolean bad() {
            return from >= 0;
        }
    }

    private final Map<JsonObject, Wall> all = new IdentityHashMap<>();
    private final Host host;

    /** Where the camera is at a moment of the scene, or null in somebody's eyes. */
    interface Host {
        ShotKeys.View film(double time);

        V3 world(V3 local);
    }

    ShotWalls(Host host) {
        this.host = host;
    }

    static Host film(TimelineScreen s) {
        return new Host() {
            @Override
            public ShotKeys.View film(double time) {
                boolean there = s.line() != null && s.line().hasCamera();
                return there ? s.eye().film(time) : null;
            }

            @Override
            public V3 world(V3 local) {
                return s.place.frame().toWorld(local);
            }
        };
    }

    private static int sum(Shots.Shot s) {
        return s.keys().hashCode() * 31 + s.till();
    }

    Wall of(Shots.Shot s) {
        Wall w = all.get(s.first());
        return w == null ? new Wall(0, 0, -1, -1) : w;
    }

    /** Once in a frame: the shot that was looked at longest ago. */
    void tick(List<Shots.Shot> shots) {
        all.keySet().removeIf(k -> shots.stream().noneMatch(s -> s.first() == k));
        long now = net.minecraft.Util.getMillis(), oldest = now - 3000;
        Shots.Shot next = null;
        for (Shots.Shot s : shots) {
            Wall w = all.get(s.first());
            long at = w == null ? 0 : w.sum != sum(s) ? 1 : w.at;
            if (at >= oldest) continue;
            oldest = at;
            next = s;
        }
        if (next != null) all.put(next.first(), look(next, now));
    }

    private Wall look(Shots.Shot s, long now) {
        int from = -1, till = -1;
        for (int t = s.from(); t < s.till(); t += Math.max(1, (s.till() - s.from()) / 60)) {
            ShotKeys.View v = host.film(t);
            if (v == null || free(v.pos())) continue;
            if (from < 0) from = t;
            till = t;
        }
        return new Wall(sum(s), now, from, till);
    }

    private boolean free(V3 local) {
        V3 w = host.world(local);
        return free(new AABB(w.x() - ROOM, w.y() - ROOM, w.z() - ROOM, w.x() + ROOM, w.y() + ROOM, w.z() + ROOM));
    }

    private static boolean free(AABB box) {
        var level = Minecraft.getInstance().level;
        var room = Shapes.create(box);
        for (BlockPos p : BlockPos.betweenClosed(
                BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty() && Shapes.joinIsNotEmpty(shape.move(p.getX(), p.getY(), p.getZ()), room, BooleanOp.AND)) return false;
        }
        return true;
    }

    // --- out of there ---

    /** Whether the shot has places of its own that can be moved; one that follows somebody has none. */
    static boolean moves(Shots.Shot s) {
        return s.keys().stream().anyMatch(k -> k.get("pos") instanceof JsonArray);
    }

    /** Moves the whole shot as little as possible, up rather than aside, until nothing is in its way. */
    boolean out(Shots.Shot s) {
        List<ShotKeys.View> way = new ArrayList<>();
        for (int t = s.from(); t < s.till(); t += Math.max(1, (s.till() - s.from()) / 40)) {
            ShotKeys.View v = host.film(t);
            if (v != null) way.add(v);
        }
        if (way.isEmpty()) return false;
        Predicate<V3> room = o -> way.stream().allMatch(v -> free(plus(v.pos(), o)));
        // best where nothing stands right before it; a wall in the picture is better than a camera in the wall
        V3 by = nearest(o -> room.test(o) && way.stream().allMatch(v -> open(v, plus(v.pos(), o))));
        if (by == null) by = nearest(room);
        if (by == null) return false;
        for (JsonObject k : s.keys()) {
            if (!(k.get("pos") instanceof JsonArray a)) continue;
            double[] was = new double[3];
            for (int i = 0; i < 3; i++) was[i] = a.get(i).getAsDouble();
            k.add("pos", numbers(was[0] + by.x(), was[1] + by.y(), was[2] + by.z()));
        }
        all.remove(s.first());
        return true;
    }

    /** Whether the picture from there is free for some blocks, in its middle and near its edges. */
    private boolean open(ShotKeys.View v, V3 local) {
        V3 from = host.world(local);
        double up = v.fov() * 0.42, side = up * 1.7;
        for (double[] to : new double[][] {{0, 0}, {-up, 0}, {up, 0}, {0, -side}, {0, side}}) {
            double pitch = Math.toRadians(Math.clamp(v.pitch() + to[0], -89, 89)), yaw = Math.toRadians(v.yaw() + to[1]);
            V3 way = new V3(Math.cos(pitch) * Math.cos(yaw), -Math.sin(pitch), Math.cos(pitch) * Math.sin(yaw));
            for (double far = 0.5; far <= BEFORE; far += 0.5) {
                V3 at = host.world(new V3(local.x() + way.x() * far, local.y() + way.y() * far, local.z() + way.z() * far));
                BlockPos p = BlockPos.containing(at.x(), at.y(), at.z());
                var level = Minecraft.getInstance().level;
                if (p.getY() >= from.y() - 1 && !level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return false;
            }
        }
        return true;
    }

    private static V3 plus(V3 a, V3 b) {
        return new V3(a.x() + b.x(), a.y() + b.y(), a.z() + b.z());
    }

    private static JsonElement numbers(double... all) {
        JsonArray out = new JsonArray();
        for (double v : all) out.add(Math.round(v * 100) / 100.0);
        return out;
    }

    /** The smallest step to a place that is good; a step up counts less than one aside, one down more. */
    static V3 nearest(Predicate<V3> good) {
        for (int shell = 1; shell <= FAR; shell++) {
            V3 best = null;
            double least = Double.MAX_VALUE;
            for (int x = -shell; x <= shell; x++)
                for (int y = -shell; y <= shell; y++)
                    for (int z = -shell; z <= shell; z++) {
                        if (Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) != shell) continue;
                        // straight or slanting in whole steps is enough further out
                        if (shell > 4 && !(slant(x, shell) && slant(y, shell) && slant(z, shell))) continue;
                        double far = Math.sqrt(x * x + z * z + y * y * (y > 0 ? 0.5 : 2));
                        if (far >= least) continue;
                        V3 o = new V3(x * STEP, y * STEP, z * STEP);
                        if (!good.test(o)) continue;
                        least = far;
                        best = o;
                    }
            if (best != null) return best;
        }
        return null;
    }

    private static boolean slant(int v, int shell) {
        return v == 0 || Math.abs(v) == shell || Math.abs(v) * 2 == shell;
    }
}
