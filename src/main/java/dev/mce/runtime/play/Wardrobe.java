package dev.mce.runtime.play;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A wardrobe of two blocks with slats in its doors: somebody inside sees out through them (D110). */
public final class Wardrobe extends HorizontalDirectionalBlock {
    static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final MapCodec<Wardrobe> CODEC = simpleCodec(Wardrobe::new);
    /** Walls around an empty middle: [half][facing][open]. */
    private static final VoxelShape[][][] SHAPES = shapes();

    public Wardrobe(BlockBehaviour.Properties how) {
        super(how);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(HALF, DoubleBlockHalf.LOWER)
                .setValue(OPEN, false));
    }

    @Override
    protected MapCodec<Wardrobe> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, HALF, OPEN);
    }

    // --- shape ---

    private static VoxelShape[][][] shapes() {
        VoxelShape[][][] out = new VoxelShape[2][4][2];
        for (int half = 0; half < 2; half++)
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int open = 0; open < 2; open++) {
                    VoxelShape s = half == 0 ? box(0, 0, 0, 16, 1, 16) : box(0, 15, 0, 16, 16, 16);
                    for (Direction side : Direction.Plane.HORIZONTAL)
                        if (side != d || open == 0) s = Shapes.or(s, wall(side));
                    out[half][d.get2DDataValue()][open] = s;
                }
        return out;
    }

    private static VoxelShape wall(Direction d) {
        return switch (d) {
            case NORTH -> box(0, 0, 0, 16, 16, 2);
            case SOUTH -> box(0, 0, 14, 16, 16, 16);
            case WEST -> box(0, 0, 0, 1, 16, 16);
            default -> box(15, 0, 0, 16, 16, 16);
        };
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        int half = s.getValue(HALF) == DoubleBlockHalf.LOWER ? 0 : 1;
        return SHAPES[half][s.getValue(FACING).get2DDataValue()][s.getValue(OPEN) ? 1 : 0];
    }

    /** The whole of it is one thing to look at and to click on. */
    @Override
    protected VoxelShape getInteractionShape(BlockState s, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    protected boolean isPathfindable(BlockState s, PathComputationType how) {
        return false;
    }

    // --- two halves ---

    static BlockPos low(BlockState s, BlockPos pos) {
        return s.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        boolean room = c.getClickedPos().getY() < c.getLevel().getMaxBuildHeight() - 1
                && c.getLevel().getBlockState(c.getClickedPos().above()).canBeReplaced(c);
        return room
                ? defaultBlockState()
                        .setValue(FACING, c.getHorizontalDirection().getOpposite())
                : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) {
        level.setBlock(pos.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), 3);
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        if (s.getValue(HALF) == DoubleBlockHalf.LOWER) return true;
        return level.getBlockState(pos.below()).is(this);
    }

    @Override
    protected BlockState updateShape(
            BlockState s, Direction from, BlockState other, LevelAccessor level, BlockPos pos, BlockPos at) {
        boolean lower = s.getValue(HALF) == DoubleBlockHalf.LOWER;
        if (from != (lower ? Direction.UP : Direction.DOWN)) return s;
        boolean whole = other.is(this) && other.getValue(HALF) != s.getValue(HALF);
        return whole ? s.setValue(OPEN, other.getValue(OPEN)) : Blocks.AIR.defaultBlockState();
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player by) {
        // the lower half drops the item, so one broken by its upper half is broken from below
        if (!level.isClientSide && s.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockPos low = pos.below();
            if (level.getBlockState(low).is(this)) level.destroyBlock(low, !by.isCreative(), by);
        }
        return super.playerWillDestroy(level, pos, s, by);
    }

    // --- doors ---

    static void open(Level level, BlockPos low, boolean open) {
        BlockState s = level.getBlockState(low);
        if (!(s.getBlock() instanceof Wardrobe) || s.getValue(OPEN) == open) return;
        level.setBlock(low, s.setValue(OPEN, open), 3);
        level.playSound(
                null,
                low.above(),
                open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
                SoundSource.BLOCKS,
                0.7f,
                0.8f);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player by, BlockHitResult hit) {
        if (by instanceof ServerPlayer p) {
            BlockPos low = low(s, pos);
            if (s.getValue(OPEN) || !Hunts.hide(p, low)) open(level, low, !s.getValue(OPEN));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
