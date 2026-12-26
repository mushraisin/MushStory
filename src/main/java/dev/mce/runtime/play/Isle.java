package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A piece of the world around somebody, small enough to be sent and shown elsewhere (D91). It is ragged below, and what
 * would stand between them and the one who looks at their face is left out.
 */
public final class Isle {
    private static final int WIDE = 2, DOWN = 5, UP = 2;
    private static final double ROUND = 2.35;

    private final Level level;
    private final BlockPos feet;
    private final Vec3 ahead;
    private final Map<String, Integer> kinds = new LinkedHashMap<>();
    private final JsonArray blocks = new JsonArray();

    private Isle(Level level, BlockPos feet, Vec3 ahead) {
        this.level = level;
        this.feet = feet;
        this.ahead = ahead;
    }

    /** Blocks count from the one the feet are in; {@code blocks} is x, y, z and the kind, again and again. */
    public static JsonObject cut(Level level, Vec3 at, float yaw) {
        BlockPos.MutableBlockPos feet =
                BlockPos.containing(at.x, at.y + 0.01, at.z).mutable();
        double high = at.y - feet.getY();
        for (int i = 0; i < 6 && empty(level, feet) && empty(level, feet.below()); i++) {
            feet.move(0, -1, 0);
            high = 0;
        }
        Isle isle = new Isle(level, feet.immutable(), Vec3.directionFromRotation(0, yaw));
        isle.ground();
        if (isle.blocks.size() < 5 * 4) isle.meadow();
        isle.above();
        JsonObject o = new JsonObject();
        JsonArray names = new JsonArray(), stands = new JsonArray();
        isle.kinds.keySet().forEach(names::add);
        stands.add(at.x - feet.getX() - 0.5);
        stands.add(Math.max(0, high));
        stands.add(at.z - feet.getZ() - 0.5);
        o.add("kinds", names);
        o.add("blocks", isle.blocks);
        o.add("stands", stands);
        o.addProperty("yaw", yaw);
        level.getBiome(feet)
                .unwrapKey()
                .ifPresent(k -> o.addProperty("biome", k.location().toString()));
        return o;
    }

    private static boolean empty(Level level, BlockPos at) {
        return level.getBlockState(at).isAir();
    }

    private void ground() {
        for (int x = -WIDE; x <= WIDE; x++)
            for (int z = -WIDE; z <= WIDE; z++)
                for (int y = 1; y <= deep(x, z); y++) add(x, -y, z, level.getBlockState(feet.offset(x, -y, z)));
    }

    /** Nothing is below somebody who hangs in the air. */
    private void meadow() {
        for (int x = -WIDE; x <= WIDE; x++)
            for (int z = -WIDE; z <= WIDE; z++)
                for (int y = 1; y <= deep(x, z); y++)
                    add(
                            x,
                            -y,
                            z,
                            (y == 1 ? Blocks.GRASS_BLOCK : y == 2 ? Blocks.DIRT : Blocks.STONE).defaultBlockState());
    }

    /** So many blocks go down here, none outside of the round. */
    private int deep(int x, int z) {
        double rough = chance(x, z, 0), far = Math.hypot(x, z) + (rough - 0.5) * 0.5;
        if (far > ROUND) return shines(x, 0, z) || shines(x, 1, z) ? 1 : 0;
        return Math.min(DOWN, 1 + (int) ((ROUND - far) * 1.4 + chance(x, z, 1)));
    }

    private double chance(int x, int z, int k) {
        return (Mth.getSeed(feet.getX() + x, k, feet.getZ() + z) >>> 20 & 1023) / 1023.0;
    }

    private void above() {
        int walls = 0;
        for (int x = -WIDE; x <= WIDE; x++)
            for (int z = -WIDE; z <= WIDE; z++) if (before(x, z) && solid(x, 0, z)) walls++;
        for (int x = -WIDE; x <= WIDE; x++)
            for (int z = -WIDE; z <= WIDE; z++) {
                if (deep(x, z) == 0) continue;
                boolean stands = true; // what hangs under a ceiling has nothing to hang on here
                for (int y = 0; y <= UP && stands; y++) {
                    BlockState s = level.getBlockState(feet.offset(x, y, z));
                    boolean hides = before(x, z) && (y > 0 ? !shines(x, y, z) : walls > 2 && solid(x, y, z));
                    boolean here = x == 0 && z == 0 && (y > 0 || solid(x, y, z));
                    stands = !s.isAir() && !hides && !here;
                    if (stands) add(x, y, z, s);
                }
            }
    }

    private boolean before(int x, int z) {
        return x * ahead.x + z * ahead.z > 0.9;
    }

    /** A lantern or a fire: it stays wherever it is. */
    private boolean shines(int x, int y, int z) {
        BlockPos at = feet.offset(x, y, z);
        return level.getBlockState(at).getLightEmission(level, at) > 5 && !solid(x, y, z);
    }

    private boolean solid(int x, int y, int z) {
        BlockPos at = feet.offset(x, y, z);
        return level.getBlockState(at).isSolidRender(level, at);
    }

    private void add(int x, int y, int z, BlockState s) {
        if (s.isAir()) return;
        int kind = kinds.computeIfAbsent(BlockStateParser.serialize(s), k -> kinds.size());
        blocks.add(x);
        blocks.add(y);
        blocks.add(z);
        blocks.add(kind);
    }
}
