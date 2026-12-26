package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Endless;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The piece of a corridor that comes again and again, with its floor, walls and ceiling (D114).
 *
 * @param start the middle of its beginning, where the feet are
 */
record Hall(BlockPos start, Direction way, int length, int wide, int tall) {
    static final int LONG = 16;

    static Hall measure(ServerLevel level, BlockPos start, Direction way, Endless.Size size) {
        Direction right = way.getClockWise();
        int up = 0, r = 0, l = 0, far = 0;
        while (up < 6 && open(level, start.above(up))) up++;
        BlockPos eye = start.above();
        while (r < 4 && open(level, eye.relative(right, r + 1))) r++;
        while (l < 4 && open(level, eye.relative(right, -l - 1))) l++;
        while (far < 32 && open(level, eye.relative(way, far))) far++;
        int wide = size.wide().orElse(Math.min(9, 1 + 2 * Math.max(r, l)));
        return new Hall(
                start,
                way,
                size.length().orElse(far < 6 || far >= 32 ? LONG : far),
                wide,
                size.tall().orElse(Math.max(2, up)));
    }

    /** Whether there is a corridor at all: walls at both sides and a ceiling. */
    static boolean there(ServerLevel level, BlockPos start, Direction way) {
        boolean right = false, left = false, above = false;
        for (int i = 1; i <= 5; i++) {
            right |= !open(level, start.above().relative(way.getClockWise(), i));
            left |= !open(level, start.above().relative(way.getCounterClockWise(), i));
            above |= !open(level, start.above(i + 1));
        }
        return right && left && above;
    }

    private static boolean open(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty();
    }

    int count() {
        return length * (tall + 2) * across();
    }

    private int across() {
        return wide + 2;
    }

    int index(int i, int j, int k) {
        return i + length * (j + (tall + 2) * k);
    }

    /** @param seg 0 is the piece itself, -1 the one before it, 1 the one after it */
    BlockPos at(int n, int seg) {
        int i = n % length, j = n / length % (tall + 2), k = n / length / (tall + 2);
        return cell(i + seg * length, j - 1, k);
    }

    private BlockPos cell(int along, int up, int side) {
        return start.relative(way, along).above(up).relative(way.getClockWise(), side - 1 - (wide - 1) / 2);
    }

    /** What closes it after the last piece that is there, one block. */
    BlockPos lid(int n, boolean ahead) {
        return cell(ahead ? 2 * length : -length - 1, n % (tall + 2) - 1, n / (tall + 2));
    }

    int lids() {
        return (tall + 2) * across();
    }

    /** Which block of the piece this one is, or -1. */
    int find(BlockPos p) {
        BlockPos d = p.subtract(start);
        Direction r = way.getClockWise();
        int i = d.getX() * way.getStepX() + d.getZ() * way.getStepZ();
        int k = d.getX() * r.getStepX() + d.getZ() * r.getStepZ() + 1 + (wide - 1) / 2;
        int j = d.getY() + 1;
        return i < 0 || j < 0 || k < 0 || i >= length || j >= tall + 2 || k >= across() ? -1 : index(i, j, k);
    }

    /** Forward, up and aside from the middle of its beginning. */
    Vec3 local(Vec3 p) {
        Vec3 d = p.subtract(origin());
        Direction r = way.getClockWise();
        return new Vec3(d.x * way.getStepX() + d.z * way.getStepZ(), d.y, d.x * r.getStepX() + d.z * r.getStepZ());
    }

    Vec3 origin() {
        Vec3 way3 = Vec3.atLowerCornerOf(way.getNormal()),
                r = Vec3.atLowerCornerOf(way.getClockWise().getNormal());
        double aside = wide % 2 == 0 ? 0.5 : 0;
        return Vec3.atBottomCenterOf(start).subtract(way3.scale(0.5)).add(r.scale(aside));
    }

    /** @param pieces how many of them before and after count too */
    boolean has(Vec3 p, int pieces) {
        Vec3 l = local(p);
        return l.x >= -pieces * length
                && l.x < (1 + pieces) * length
                && Math.abs(l.z) < wide / 2.0 + 0.5
                && l.y > -1
                && l.y < tall + 1;
    }

    // --- what it is like ---

    BlockState[] read(ServerLevel level) {
        BlockState[] out = new BlockState[count()];
        for (int n = 0; n < out.length; n++) out[n] = level.getBlockState(at(n, 0));
        return out;
    }

    /** One of the usual kind: planks, walls, a lantern every eight blocks. */
    BlockState[] built(ResourceLocation walls) {
        BlockState wall = BuiltInRegistries.BLOCK
                .getOptional(walls)
                .orElse(Blocks.STONE_BRICKS)
                .defaultBlockState();
        BlockState[] out = new BlockState[count()];
        Arrays.fill(out, wall);
        for (int i = 0; i < length; i++)
            for (int k = 1; k <= wide; k++) {
                out[index(i, 0, k)] = Blocks.DARK_OAK_PLANKS.defaultBlockState();
                for (int j = 1; j <= tall; j++) out[index(i, j, k)] = Blocks.AIR.defaultBlockState();
                if (i % 8 == 4 && k == (wide + 1) / 2)
                    out[index(i, tall, k)] = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
            }
        return out;
    }

    static BlockState[] changed(BlockState[] base, Endless.Round r) {
        BlockState[] out = base.clone();
        Optional<Block> from = r.from().flatMap(BuiltInRegistries.BLOCK::getOptional),
                to = r.to().flatMap(BuiltInRegistries.BLOCK::getOptional);
        for (int n = 0; n < out.length; n++) {
            if (from.isPresent() && to.isPresent() && out[n].is(from.get()))
                out[n] = to.get().withPropertiesOf(out[n]);
            if (r.unlit() && out[n].getLightEmission() > 0) out[n] = out(out[n]);
        }
        return out;
    }

    /** A lamp that does not burn, or nothing where that kind always burns. */
    private static BlockState out(BlockState s) {
        var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        return s.hasProperty(lit) ? s.setValue(lit, false) : Blocks.AIR.defaultBlockState();
    }

    // --- kept ---

    JsonObject save(BlockState[] base) {
        JsonObject o = new JsonObject();
        o.addProperty("start", start.asLong());
        o.addProperty("way", way.get2DDataValue());
        o.addProperty("long", length);
        o.addProperty("wide", wide);
        o.addProperty("tall", tall);
        Map<BlockState, Integer> kinds = new LinkedHashMap<>();
        JsonArray cells = new JsonArray(), names = new JsonArray();
        for (BlockState s : base) cells.add(kinds.computeIfAbsent(s, x -> kinds.size()));
        kinds.keySet().forEach(s -> names.add(BlockStateParser.serialize(s)));
        o.add("kinds", names);
        o.add("cells", cells);
        return o;
    }

    static Hall load(JsonObject o) {
        return new Hall(
                BlockPos.of(o.get("start").getAsLong()),
                Direction.from2DDataValue(o.get("way").getAsInt()),
                o.get("long").getAsInt(),
                o.get("wide").getAsInt(),
                o.get("tall").getAsInt());
    }

    static BlockState[] base(JsonObject o) {
        JsonArray names = o.getAsJsonArray("kinds"), cells = o.getAsJsonArray("cells");
        BlockState[] kinds = new BlockState[names.size()], out = new BlockState[cells.size()];
        for (int i = 0; i < kinds.length; i++) kinds[i] = state(names.get(i).getAsString());
        for (int i = 0; i < out.length; i++) out[i] = kinds[cells.get(i).getAsInt()];
        return out;
    }

    private static BlockState state(String s) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), s, false)
                    .blockState();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return Blocks.AIR.defaultBlockState();
        }
    }
}
