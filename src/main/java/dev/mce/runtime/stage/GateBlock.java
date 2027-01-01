package dev.mce.runtime.stage;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A stone arch with still water standing in it (D231): whoever goes through is in another place or another world. */
public final class GateBlock extends BaseEntityBlock {
    private static final MapCodec<GateBlock> CODEC = simpleCodec(p -> new GateBlock());
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** The arch is wider than the block: its pillars stand over the edges. */
    private static final VoxelShape LOW_X = Shapes.or(Block.box(-9, 0, 4, 25, 4, 12), Block.box(-10, 4, 5, -4, 16, 11), Block.box(20, 4, 5, 26, 16, 11)),
            LOW_Z = Shapes.or(Block.box(4, 0, -9, 12, 4, 25), Block.box(5, 4, -10, 11, 16, -4), Block.box(5, 4, 20, 11, 16, 26)),
            HIGH_X = Shapes.or(Block.box(-10, 0, 5, -4, 22, 11), Block.box(20, 0, 5, 26, 22, 11), Block.box(-4, 22, 5, 20, 28, 11)),
            HIGH_Z = Shapes.or(Block.box(5, 0, -10, 11, 22, -4), Block.box(5, 0, 20, 11, 22, 26), Block.box(5, 22, -4, 11, 28, 20));
    /** What is pointed at: the whole arch with its opening, from either half. */
    private static final VoxelShape AIM_X = Block.box(-10, 0, 4, 26, 45, 12), AIM_Z = Block.box(4, 0, -10, 12, 45, 26);
    private static final VoxelShape AIM_X_HIGH = AIM_X.move(0, -1, 0), AIM_Z_HIGH = AIM_Z.move(0, -1, 0);

    private static Supplier<Block> block;
    private static Supplier<Item> item;
    private static Supplier<BlockEntityType<GateEntity>> kind;

    private GateBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.DEEPSLATE)
                .strength(3, 1200)
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK)
                .lightLevel(s -> 7)
                .sound(SoundType.DEEPSLATE));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    /** @param tab where those who build find it */
    public static void register(String modId, IEventBus modBus, ResourceKey<CreativeModeTab> tab) {
        DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, modId);
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<BlockEntityType<?>> kinds = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, modId);
        block = blocks.register("gate", GateBlock::new);
        item = items.register("gate", () -> new Carried(block.get()));
        kind = kinds.register("gate", () -> BlockEntityType.Builder.of(GateEntity::new, block.get()).build(null));
        blocks.register(modBus);
        items.register(modBus);
        kinds.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(tab)) e.accept(item.get());
        });
    }

    public static BlockEntityType<GateEntity> kind() {
        return kind.get();
    }

    public static Block block() {
        return block.get();
    }

    static BlockPos foot(BlockState s, BlockPos at) {
        return s.getValue(HALF) == DoubleBlockHalf.UPPER ? at.below() : at;
    }

    /** Where one stands who came out of it. */
    static Vec3 before(BlockPos foot, Direction faces) {
        return Vec3.atBottomCenterOf(foot).add(faces.getStepX() * 1.6, 0, faces.getStepZ() * 1.6);
    }

    @Override
    protected MapCodec<GateBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> to) {
        to.add(FACING, HALF);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    private static boolean wide(BlockState s) {
        return s.getValue(FACING).getAxis() == Direction.Axis.Z;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext who) {
        boolean low = s.getValue(HALF) == DoubleBlockHalf.LOWER;
        return wide(s) ? low ? AIM_X : AIM_X_HIGH : low ? AIM_Z : AIM_Z_HIGH;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext who) {
        boolean low = s.getValue(HALF) == DoubleBlockHalf.LOWER;
        return wide(s) ? low ? LOW_X : HIGH_X : low ? LOW_Z : HIGH_Z;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext in) {
        BlockPos at = in.getClickedPos();
        if (at.getY() >= in.getLevel().getMaxBuildHeight() - 1 || !in.getLevel().getBlockState(at.above()).canBeReplaced(in)) return null;
        return defaultBlockState().setValue(FACING, in.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos at, BlockState s, LivingEntity by, ItemStack from) {
        level.setBlock(at.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        if (level.getBlockEntity(at) instanceof GateEntity g) g.placed();
        if (by instanceof ServerPlayer p && p.hasPermissions(2) && p.isCreative()) GateEntity.ask(p, at);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction from, BlockState other, LevelAccessor level, BlockPos at, BlockPos there) {
        boolean low = s.getValue(HALF) == DoubleBlockHalf.LOWER;
        if (from == (low ? Direction.UP : Direction.DOWN) && !other.is(this)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(s, from, other, level, at, there);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos at, BlockState next, boolean moved) {
        if (!next.is(this) && level instanceof ServerLevel in && level.getBlockEntity(at) instanceof GateEntity g)
            Gates.remove(in.getServer(), g.place());
        super.onRemove(s, level, at, next, moved);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos at, BlockState s) {
        return s.getValue(HALF) == DoubleBlockHalf.LOWER ? new GateEntity(at, s) : null;
    }

    /** The author sets where it leads; for all others a click is as good as a step. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos at, Player by, BlockHitResult hit) {
        BlockPos foot = foot(s, at);
        if (by instanceof ServerPlayer p) {
            if (p.isCreative() && p.hasPermissions(2) && !p.isShiftKeyDown()) GateEntity.ask(p, foot);
            else if (level.getBlockEntity(foot) instanceof GateEntity g) g.go(p);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void entityInside(BlockState s, Level level, BlockPos at, Entity who) {
        if (!(who instanceof ServerPlayer p) || p.isSpectator() || p.isPassenger()) return;
        BlockPos foot = foot(s, at);
        Vec3 off = p.position().subtract(Vec3.atBottomCenterOf(foot));
        // whoever flies does not step over the threshold and stops 0.55 before the middle
        if (Math.abs(wide(s) ? off.z : off.x) > 0.6 || Math.abs(wide(s) ? off.x : off.z) > 0.9) return;
        if (p.isOnPortalCooldown()) {
            p.setPortalCooldown(20); // first out of it again
            return;
        }
        if (level.getBlockEntity(foot) instanceof GateEntity g && g.walks()) g.go(p);
    }

    @Override
    public void animateTick(BlockState s, Level level, BlockPos at, RandomSource random) {
        if (s.getValue(HALF) == DoubleBlockHalf.LOWER && random.nextInt(90) == 0)
            level.playLocalSound(at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.25f, 0.5f + random.nextFloat() * 0.2f, false);
    }

    private static final class Carried extends BlockItem {
        Carried(Block of) {
            super(of, new Properties());
        }

        @Override
        public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("block.mce.gate.about").withStyle(ChatFormatting.GRAY));
        }
    }
}
