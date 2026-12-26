package dev.mce.runtime.play;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A stone flower full of still water with a moth over it (D177): here a player looks at their skills. */
public final class StillBowl extends BaseEntityBlock {
    private static final MapCodec<StillBowl> CODEC = simpleCodec(p -> new StillBowl());
    private static final VoxelShape SHAPE =
            Shapes.or(Block.box(4, 0, 4, 12, 4, 12), Block.box(2, 4, 2, 14, 6, 14), Block.box(1, 6, 1, 15, 10, 15));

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
            if (e.getTabKey().equals(tab)) e.accept(item.get());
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
        return SHAPE;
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
