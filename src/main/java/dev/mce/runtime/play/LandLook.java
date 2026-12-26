package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Looks at a whole square of the land little by little; what is not loaded is loaded for a moment (D106). */
public final class LandLook {
    private static final TicketType<ChunkPos> LOOKS =
            TicketType.create("mce_map", Comparator.comparingLong(ChunkPos::toLong), 60);

    private final ServerLevel level;
    private final int x0, z0, size;
    private final Deque<ChunkPos> left;

    public LandLook(ServerLevel level, int x0, int z0, int size) {
        this.level = level;
        this.x0 = x0;
        this.z0 = z0;
        this.size = size;
        Land land = Land.of(level);
        List<ChunkPos> all = new ArrayList<>();
        int side = size / 16;
        for (int i = 0; i < side * side; i++) {
            ChunkPos at = new ChunkPos((x0 >> 4) + i % side, (z0 >> 4) + i / side);
            if (!land.has(at.toLong())) all.add(at);
        }
        double mx = x0 + size / 2.0, mz = z0 + size / 2.0; // from the middle outwards
        all.sort(Comparator.comparingDouble(c -> Math.hypot(c.getMiddleBlockX() - mx, c.getMiddleBlockZ() - mz)));
        left = new ArrayDeque<>(all);
    }

    public boolean of(ServerLevel level, int x0, int z0, int size) {
        return this.level == level && this.x0 == x0 && this.z0 == z0 && this.size == size;
    }

    public boolean done() {
        return left.isEmpty();
    }

    public void go(int many) {
        Land land = Land.of(level);
        for (int i = Math.min(many, left.size()); i > 0; i--) {
            ChunkPos at = left.poll();
            var chunk = level.getChunkSource().getChunkNow(at.x, at.z);
            if (chunk != null) land.look(level, chunk);
            else {
                level.getChunkSource().addRegionTicket(LOOKS, at, 0, at);
                left.add(at);
            }
        }
    }

    /** @param where the corner of a square, its size and how fine it is; asked for again while there is more */
    public static JsonObject answer(Map<UUID, LandLook> lands, ServerPlayer p, String where) {
        String[] t = where.split(" ");
        int x = Integer.parseInt(t[0]), z = Integer.parseInt(t[1]), size = Math.clamp(Integer.parseInt(t[2]), 64, 4096);
        int step = Math.max(Land.STEP, size / (t.length > 3 && t[3].equals("256") ? 256 : 128));
        LandLook l = lands.get(p.getUUID());
        if (l == null || !l.of(p.serverLevel(), x, z, size))
            lands.put(p.getUUID(), l = new LandLook(p.serverLevel(), x, z, size));
        l.go(96);
        JsonObject o = new JsonObject();
        o.addProperty("x", x);
        o.addProperty("z", z);
        o.addProperty("size", size);
        o.addProperty("step", step);
        o.addProperty("more", !l.done());
        o.addProperty("land", Land.of(p.serverLevel()).packed(x, z, size / step, step, k -> true));
        return o;
    }
}
