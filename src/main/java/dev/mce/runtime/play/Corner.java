package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.story.Travel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * A corner the author has built, for a window that shows a place of blocks (D172). They stand before the counter or the
 * wall and look at it; in the window it is seen from there, whichever way it looks in the world.
 */
public final class Corner {
    /** So far to each side, behind the counter, over the floor. */
    private static final int WIDE = 7, HIGH = 5, FAR = 4;

    private final ServerLevel level;
    private final BlockPos start;
    private final Direction ahead;
    private final Rotation turn;
    private final Map<String, Integer> kinds = new LinkedHashMap<>();
    private final JsonArray blocks = new JsonArray();
    private boolean shines;

    private Corner(ServerLevel level, BlockPos start, Direction ahead) {
        this.level = level;
        this.start = start;
        this.ahead = ahead;
        Rotation found = Rotation.NONE;
        for (Rotation r : Rotation.values()) if (r.rotate(ahead) == Direction.NORTH) found = r;
        turn = found;
    }

    /** It may be far from everybody: once its land is loaded, {@code then} is done. */
    public static void when(ServerPlayer p, Optional<String> anchor, Runnable then) {
        var spot = anchor.isEmpty() ? Optional.<Travel.Spot>empty() : Travel.spot(p, V3.ZERO, anchor);
        List<Reach.Spot> where = spot.map(s -> List.of(new Reach.Spot(s.level(), s.pos()))).orElse(List.of());
        MceServices.get().npcs().reach().then(where, then);
    }

    /** With a counter; "" when the author has named no place, or it is not there. */
    public static String shop(ServerPlayer p, Optional<String> anchor) {
        return at(p, anchor).map(c -> c.shop().toString()).orElse("");
    }

    /** With a wall things can hang on; "" also when there is none before them. */
    public static String board(ServerPlayer p, Optional<String> anchor) {
        return at(p, anchor).filter(c -> c.first(1, 2) > 0).map(c -> c.board().toString()).orElse("");
    }

    private static Optional<Corner> at(ServerPlayer p, Optional<String> anchor) {
        if (anchor.isEmpty()) return Optional.empty();
        return Travel.spot(p, V3.ZERO, anchor).map(s -> new Corner(
                s.level(), BlockPos.containing(s.pos().add(0, 0.01, 0)), s.turn().rotate(Direction.EAST)));
    }

    /** The counter is the first thing before them; what they stand on is before it. */
    private JsonObject shop() {
        int first = first(0, 1), counter = first == 0 ? 2 : first, found = 0;
        for (int x = -1; x <= 3; x++) if (!world(x, 0, 1, 1, counter).isAir()) found++;
        for (int z = -3; z <= 3; z++)
            for (int x = -WIDE; x <= WIDE; x++)
                for (int y = -1; y <= HIGH; y++) {
                    if (y >= 0 && z > 1 || y >= 2 && z == 1 && Math.abs(x) < 5) continue; // it would stand before the picture
                    if (z == 0 && y >= 0 && y < 2 && (x == -2 || x == -3)) continue; // the trader stands there
                    BlockState s = world(x, y, z, 1, counter);
                    if (z == 1 && y == 0 && found < 3 && s.isAir()) s = Blocks.SPRUCE_PLANKS.defaultBlockState();
                    add(x, y, z, s);
                }
        return done();
    }

    private JsonObject board() {
        int wall = first(1, 2);
        for (int z = -3; z <= 2; z++)
            for (int x = -WIDE; x <= WIDE; x++)
                for (int y = -1; y <= HIGH; y++) {
                    if (y >= 0 && z > 0 || y >= 1 && z == 0 && Math.abs(x) < 5) continue;
                    BlockState s = world(x, y, z, -1, wall);
                    // the candles need something to stand on
                    if (z == 0 && y == 0 && Math.abs(x) < 3 && s.isAir())
                        s = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
                    add(x, y, z, s);
                }
        if (!shines) add(5, 1, 0, Blocks.LANTERN.defaultBlockState());
        return done();
    }

    /** How many blocks before them the first solid one is, between these heights; 0 when there is none. */
    private int first(int low, int high) {
        for (int far = 1; far <= FAR; far++)
            for (int y = low; y <= high; y++)
                if (level.getBlockState(start.relative(ahead, far).above(y)).isSolid()) return far;
        return 0;
    }

    /** @param row the row of the picture that stands {@code far} blocks before them */
    private BlockState world(int x, int y, int z, int row, int far) {
        return level.getBlockState(
                start.relative(ahead, far + row - z).relative(ahead.getClockWise(), x).above(y));
    }

    private void add(int x, int y, int z, BlockState s) {
        if (s.isAir() || s.is(Blocks.BARRIER) || s.is(Blocks.LIGHT) || s.is(Blocks.STRUCTURE_VOID)) return;
        shines |= s.getLightEmission() > 5;
        blocks.add(x);
        blocks.add(y);
        blocks.add(z);
        blocks.add(kinds.computeIfAbsent(BlockStateParser.serialize(s.rotate(turn)), k -> kinds.size()));
    }

    private JsonObject done() {
        JsonArray names = new JsonArray(), stands = new JsonArray();
        kinds.keySet().forEach(names::add);
        for (int i = 0; i < 3; i++) stands.add(0);
        JsonObject o = new JsonObject();
        o.add("kinds", names);
        o.add("blocks", blocks);
        o.add("stands", stands);
        o.addProperty("yaw", 0);
        level.getBiome(start).unwrapKey().ifPresent(k -> o.addProperty("biome", k.location().toString()));
        return o;
    }
}
