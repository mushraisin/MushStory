package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.Optional;
import java.util.Set;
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
    /** The larger one: it has to fit into one section of 16 blocks. */
    private static final int FAR = 6;
    private static final double ROUND = 2.35;

    private final Level level;
    private final BlockPos feet;
    private final Vec3 ahead;
    private final Map<String, Integer> kinds = new LinkedHashMap<>();
    private final Set<BlockPos> unseen = new HashSet<>();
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

    /**
     * A larger piece of a place, for whoever chooses where to go (D233): seen from where one arrives, looking the way they
     * look there. Under the open sky trees and houses stay, below a ceiling only what is low.
     */
    public static JsonObject place(Level level, Vec3 at, float yaw) {
        BlockPos.MutableBlockPos feet = BlockPos.containing(at.x, at.y + 0.01, at.z).mutable();
        for (int i = 0; i < 6 && empty(level, feet) && empty(level, feet.below()); i++) feet.move(0, -1, 0);
        Isle isle = new Isle(level, feet.immutable(), Vec3.directionFromRotation(0, yaw));
        boolean sky = !level.dimensionType().hasCeiling() && level.canSeeSky(feet.above());
        Map<BlockPos, BlockState> all = new LinkedHashMap<>();
        for (int x = -FAR; x <= FAR; x++)
            for (int z = -FAR; z <= FAR; z++) {
                double far = Math.hypot(x, z) + (isle.chance(x, z, 0) - 0.5) * 0.8;
                if (far > FAR) continue;
                int deep = Math.min(6, 1 + (int) ((FAR - far) * 1.05 + isle.chance(x, z, 1) * 1.4)), high = sky ? 7 : isle.before(x, z) ? 1 : 4;
                boolean stands = true;
                for (int y = -deep; y <= high; y++) {
                    BlockState s = level.getBlockState(feet.offset(x, y, z));
                    if (y >= 0 && !sky) stands &= !s.isAir();
                    if (stands && !s.isAir()) all.put(new BlockPos(x, y, z), s);
                    if (isle.hidden(x, y, z, deep)) isle.unseen.add(new BlockPos(x, y, z));
                }
            }
        held(all).forEach(b -> {
            if (!isle.unseen.contains(b)) isle.add(b.getX(), b.getY(), b.getZ(), all.get(b));
        });
        if (isle.blocks.size() < 5 * 4) isle.meadow();
        JsonObject o = isle.json(yaw);
        level.getBiome(feet).unwrapKey().ifPresent(k -> o.addProperty("biome", k.location().toString()));
        return o;
    }

    /** A piece of land for a world that has no place yet, of the block that stands for it; the same one each time. */
    static JsonObject made(Level level, Optional<ResourceLocation> item, String id) {
        Isle isle = new Isle(level, new BlockPos(id.hashCode() % 9973, 0, id.length()), Vec3.ZERO);
        BlockState top = item.map(BuiltInRegistries.BLOCK::get)
                .map(b -> b.defaultBlockState())
                .filter(s -> s.isSolidRender(level, BlockPos.ZERO))
                .orElse(Blocks.GRASS_BLOCK.defaultBlockState());
        boolean grass = top.is(Blocks.GRASS_BLOCK);
        double side = isle.chance(0, 0, 5) * Math.PI * 2, hx = Math.cos(side) * 2.6, hz = Math.sin(side) * 2.6;
        for (int x = -FAR; x <= FAR; x++)
            for (int z = -FAR; z <= FAR; z++) {
                double far = Math.hypot(x, z) + (isle.chance(x, z, 0) - 0.5) * 1.2;
                if (far > FAR - 1) continue;
                int deep = Math.min(6, 1 + (int) ((FAR - 1 - far) * 1.15 + isle.chance(x, z, 1) * 1.4));
                int high = (int) Math.max(0, 3.4 - Math.hypot(x - hx, z - hz) * 1.05 + isle.chance(x, z, 2) * 0.6); // a hill at one side
                for (int y = -deep; y < high; y++) {
                    int under = high - 1 - y;
                    isle.add(x, y, z, under == 0 ? top : !grass ? top : under < 3 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState());
                }
            }
        return isle.json(0);
    }

    private JsonObject json(float yaw) {
        JsonObject o = new JsonObject();
        JsonArray names = new JsonArray(), stands = new JsonArray();
        kinds.keySet().forEach(names::add);
        for (int i = 0; i < 3; i++) stands.add(0);
        o.add("kinds", names);
        o.add("blocks", blocks);
        o.add("stands", stands);
        o.addProperty("yaw", yaw);
        return o;
    }

    /** What hangs together with the ground; a crown whose trunk is not on the piece is left out. */
    private static Set<BlockPos> held(Map<BlockPos, BlockState> all) {
        Set<BlockPos> out = new LinkedHashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        all.keySet().forEach(b -> {
            if (b.getY() < 0 && out.add(b)) next.add(b);
        });
        while (!next.isEmpty()) {
            BlockPos b = next.poll();
            for (BlockPos n : BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, 1, 1)))
                if (all.containsKey(n) && !out.contains(n)) {
                    out.add(n.immutable());
                    next.add(n.immutable());
                }
        }
        return out;
    }

    /** All around it is stone: nobody sees it. */
    private boolean hidden(int x, int y, int z, int deep) {
        if (y <= 1 - deep || Math.hypot(x, z) > FAR - 1.6) return false;
        for (var d : net.minecraft.core.Direction.values())
            if (!solid(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ())) return false;
        return true;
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
