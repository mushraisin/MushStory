package dev.mce.runtime.play;

import dev.mce.data.model.Hunted;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * Somewhere a player can hide (D110).
 *
 * @param out where they look from it, and where whoever looks for them stands
 */
record HidePlace(Kind kind, BlockPos pos, Direction out) {
    enum Kind {
        /** They stand inside and see through the slats. */
        WARDROBE,
        /** They lie under a bed. */
        UNDER,
        /** They sit in any other block and see out through a gap. */
        INSIDE
    }

    /** What can be there; null when nobody can hide in this block. */
    static HidePlace at(Level level, BlockPos pos, Hunted.Hide how, Direction to) {
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof Wardrobe)
            return new HidePlace(Kind.WARDROBE, Wardrobe.low(s, pos), s.getValue(Wardrobe.FACING));
        if (s.getBlock() instanceof BedBlock) {
            Direction head = s.getValue(BedBlock.FACING);
            BlockPos foot = s.getValue(BedBlock.PART) == BedPart.FOOT ? pos : pos.relative(head.getOpposite());
            Direction side = to == head ? head.getClockWise() : to;
            return new HidePlace(
                    Kind.UNDER,
                    foot,
                    free(level, foot, head.getOpposite(), side, head.getClockWise(), head.getCounterClockWise()));
        }
        if (how.blocks().stream().noneMatch(b -> is(s, b))) return null;
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) pos = pos.below();
        return new HidePlace(
                Kind.INSIDE,
                pos,
                free(level, pos, to, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST));
    }

    /** For the hint: 0 no place, 1 it opens at a click, 2 the player has to duck. */
    static int how(BlockState s, List<String> blocks) {
        if (s.getBlock() instanceof Wardrobe) return 1;
        return s.getBlock() instanceof BedBlock || blocks.stream().anyMatch(b -> is(s, b)) ? 2 : 0;
    }

    private static boolean is(BlockState s, String what) {
        boolean tag = what.startsWith("#");
        ResourceLocation id = ResourceLocation.tryParse(tag ? what.substring(1) : what);
        if (id == null) return false;
        return tag
                ? s.is(TagKey.create(Registries.BLOCK, id))
                : BuiltInRegistries.BLOCK.getKey(s.getBlock()).equals(id);
    }

    /** The first side nothing stands at. */
    private static Direction free(Level level, BlockPos pos, Direction... sides) {
        for (Direction d : sides) {
            BlockPos at = pos.relative(d);
            if (level.getBlockState(at).getCollisionShape(level, at).isEmpty()) return d;
        }
        return sides[0];
    }

    /** All around, the nearest first. */
    static List<HidePlace> near(Level level, Vec3 to, int far, Hunted.Hide how) {
        List<HidePlace> out = new ArrayList<>();
        BlockPos middle = BlockPos.containing(to);
        for (BlockPos b : BlockPos.betweenClosed(middle.offset(-far, -2, -far), middle.offset(far, 2, far))) {
            if (level.getBlockState(b).isAir()) continue;
            HidePlace h = at(level, b.immutable(), how, Direction.NORTH);
            if (h != null && !out.contains(h)) out.add(h);
        }
        out.sort(Comparator.comparingDouble(h -> h.before().distanceToSqr(to)));
        return out;
    }

    static Optional<HidePlace> of(Level level, BlockPos pos, Hunted.Hide how, Direction to) {
        return Optional.ofNullable(at(level, pos, how, to));
    }

    boolean still(Level level, Hunted.Hide how) {
        HidePlace h = at(level, pos, how, out);
        return h != null && h.kind == kind && h.pos.equals(pos);
    }

    // --- places ---

    private Vec3 to(double ahead, double up) {
        return Vec3.atBottomCenterOf(pos).add(out.getStepX() * ahead, up, out.getStepZ() * ahead);
    }

    /** Where whoever looks into it stands. */
    Vec3 before() {
        return to(kind == Kind.WARDROBE ? 1.3 : 1.1, 0);
    }

    /** Where the body of the player is. */
    Vec3 body() {
        return switch (kind) {
            case WARDROBE -> to(-0.06, 1 / 16.0);
            case UNDER -> to(0, 0);
            case INSIDE -> to(0.85, 0);
        };
    }

    /** Where they look from. */
    Vec3 eye() {
        return switch (kind) {
            // through one of the doors: in the middle there is only wood
            case WARDROBE ->
                to(-0.06, 1.62)
                        .add(
                                -out.getClockWise().getStepX() * 0.17,
                                0,
                                -out.getClockWise().getStepZ() * 0.17);
            case UNDER -> to(0.1, 0.11);
            case INSIDE -> to(0.52, 0.72);
        };
    }

    float turn() {
        return out.toYRot();
    }
}
