package dev.mce.runtime.play;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.util.Base64;
import net.minecraft.world.level.ChunkPos;

/** Which chunks a player has seen, for good (D139). Kept in squares of 32 chunks, a bit for each, so a long way costs little. */
final class SeenLand {
    private static final int SIDE = 32, WORDS = SIDE * SIDE / Long.SIZE;

    private final Long2ObjectOpenHashMap<long[]> all = new Long2ObjectOpenHashMap<>();
    private int count;
    /** Its edges, in chunks; the last ones are inside. */
    private int x0, z0, x1, z1;

    int count() {
        return count;
    }

    private static int bit(int cx, int cz) {
        return Math.floorMod(cz, SIDE) * SIDE + Math.floorMod(cx, SIDE);
    }

    boolean add(int cx, int cz) {
        long[] of = all.computeIfAbsent(
                ChunkPos.asLong(Math.floorDiv(cx, SIDE), Math.floorDiv(cz, SIDE)), k -> new long[WORDS]);
        int b = bit(cx, cz);
        if ((of[b >> 6] & 1L << b) != 0) return false;
        of[b >> 6] |= 1L << b;
        x0 = count == 0 ? cx : Math.min(x0, cx);
        z0 = count == 0 ? cz : Math.min(z0, cz);
        x1 = count == 0 ? cx : Math.max(x1, cx);
        z1 = count == 0 ? cz : Math.max(z1, cz);
        count++;
        return true;
    }

    boolean has(long chunk) {
        int cx = ChunkPos.getX(chunk), cz = ChunkPos.getZ(chunk);
        long[] of = all.get(ChunkPos.asLong(Math.floorDiv(cx, SIDE), Math.floorDiv(cz, SIDE)));
        int b = bit(cx, cz);
        return of != null && (of[b >> 6] & 1L << b) != 0;
    }

    /** The edges in blocks: west, north, east, south. */
    int[] edges() {
        return count == 0 ? new int[4] : new int[] {x0 * 16, z0 * 16, x1 * 16 + 16, z1 * 16 + 16};
    }

    /** The same, and this square is inside. */
    int[] edges(int x, int z, int size) {
        if (count == 0) return new int[] {x, z, x + size, z + size};
        int[] e = edges();
        return new int[] {Math.min(e[0], x), Math.min(e[1], z), Math.max(e[2], x + size), Math.max(e[3], z + size)};
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        all.forEach((k, of) -> {
            ByteBuffer b = ByteBuffer.allocate(WORDS * Long.BYTES);
            b.asLongBuffer().put(of);
            o.addProperty(
                    ChunkPos.getX(k) + " " + ChunkPos.getZ(k),
                    Base64.getEncoder().encodeToString(b.array()));
        });
        return o;
    }

    static SeenLand of(JsonElement from) {
        SeenLand l = new SeenLand();
        if (from.isJsonArray()) { // as it was kept before: chunk by chunk
            from.getAsJsonArray().forEach(k -> l.add(ChunkPos.getX(k.getAsLong()), ChunkPos.getZ(k.getAsLong())));
            return l;
        }
        from.getAsJsonObject().entrySet().forEach(e -> {
            String[] at = e.getKey().split(" ");
            int rx = Integer.parseInt(at[0]) * SIDE, rz = Integer.parseInt(at[1]) * SIDE;
            var words = ByteBuffer.wrap(Base64.getDecoder().decode(e.getValue().getAsString()))
                    .asLongBuffer();
            for (int i = 0; i < SIDE * SIDE; i++)
                if ((words.get(i >> 6) & 1L << i) != 0) l.add(rx + i % SIDE, rz + i / SIDE);
        });
        return l;
    }
}
