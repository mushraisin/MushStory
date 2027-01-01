package dev.mce.runtime.play;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A basin of still water between two bent horns with a moth over it (D177): here a player looks at their skills. */
public final class StillBowl extends BaseEntityBlock {
    private static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final MapCodec<StillBowl> CODEC = simpleCodec(p -> new StillBowl());
    /** Its open sides: north and south, then west and east. */
    private static final VoxelShape ALONG = Shapes.or(
                    Block.box(-8, 0, -5, 24, 3, 21), Block.box(-2, 3, -3, 18, 13, 19), Block.box(-7, 3, 4, -1, 26, 12), Block.box(17, 3, 4, 23, 26, 12)),
            ACROSS = Shapes.or(
                    Block.box(-5, 0, -8, 21, 3, 24), Block.box(-3, 3, -2, 19, 13, 18), Block.box(4, 3, -7, 12, 26, -1), Block.box(4, 3, 17, 12, 26, 23));

    private static Supplier<Block> block;
    private static Supplier<Item> item;
    private static Supplier<BlockEntityType<Still>> still;

    private StillBowl() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.DEEPSLATE)
                .strength(2.5f, 6)
                .requiresCorrectToolForDrops()
                .noOcclusion()
                .lightLevel(s -> 4)
                .sound(SoundType.DEEPSLATE));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> to) {
        to.add(FACING);
    }

    /** The water is open to whoever puts it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext in) {
        return defaultBlockState().setValue(FACING, in.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation by) {
        return s.setValue(FACING, by.rotate(s.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror by) {
        return s.rotate(by.getRotation(s.getValue(FACING)));
    }

    public static Item item() {
        return item.get();
    }

    /** @param tab where those who build find it */
    public static void register(String modId, IEventBus modBus, ResourceKey<CreativeModeTab> tab) {
        DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, modId);
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<BlockEntityType<?>> kinds = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, modId);
        block = blocks.register("still_bowl", StillBowl::new);
        item = items.register("still_bowl", () -> new Carried(block.get()));
        still = kinds.register(
                "still_bowl",
                () -> BlockEntityType.Builder.of(Still::new, block.get()).build(null));
        blocks.register(modBus);
        items.register(modBus);
        kinds.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (dev.mce.core.Ready.here() && e.getTabKey().equals(tab)) e.accept(item.get());
        });
    }

    public static BlockEntityType<Still> still() {
        return still.get();
    }

    public static boolean is(BlockState s) {
        return s.is(block.get());
    }

    public static Block block() {
        return block.get();
    }

    @Override
    protected MapCodec<StillBowl> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext who) {
        return s.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG : ACROSS;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos at, BlockState s) {
        return new Still(at, s);
    }

    /** With anything in the hand; one who has no skills yet only touches the water. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos at, Player by, BlockHitResult hit) {
        if (by instanceof ServerPlayer p && !GrowRun.onPlace(p))
            level.playSound(null, at, SoundEvents.AMBIENT_UNDERWATER_EXIT, SoundSource.BLOCKS, 0.12f, 1.7f);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState s, Level level, BlockPos at, RandomSource random) {
        if (random.nextInt(60) == 0)
            level.playLocalSound(at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.12f, 1.2f + random.nextFloat() * 0.5f, false);
    }

    /** Only so that the moth over the water can be drawn. */
    public static final class Still extends BlockEntity {
        Still(BlockPos at, BlockState s) {
            super(still.get(), at, s);
        }
    }

    private static final class Carried extends BlockItem {
        Carried(Block of) {
            super(of, new Properties());
        }

        @Override
        public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("block.mce.still_bowl.about").withStyle(ChatFormatting.GRAY));
        }
    }
}
