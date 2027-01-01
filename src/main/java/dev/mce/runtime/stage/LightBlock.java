package dev.mce.runtime.stage;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Light without a lamp (D235): it hangs in the air where the author has put it. Only who holds another one sees where it
 * is and can change it or take it away.
 */
public final class LightBlock extends BaseEntityBlock {
    private static final MapCodec<LightBlock> CODEC = simpleCodec(p -> new LightBlock());
    private static final VoxelShape AIM = Block.box(4, 4, 4, 12, 12, 12);

    private static Supplier<Block> block;
    private static Supplier<Item> item;
    private static Supplier<BlockEntityType<LightEntity>> kind;

    private LightBlock() {
        super(BlockBehaviour.Properties.of()
                .instabreak()
                .noCollission()
                .noOcclusion()
                .noLootTable()
                .pushReaction(PushReaction.BLOCK)
                .lightLevel(s -> 1) // so that whatever puts lamps out finds it as well
                .sound(SoundType.AMETHYST));
    }

    /** @param tab where those who build find it */
    public static void register(String modId, IEventBus modBus, ResourceKey<CreativeModeTab> tab) {
        DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, modId);
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<BlockEntityType<?>> kinds = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, modId);
        block = blocks.register("light", LightBlock::new);
        item = items.register("light", () -> new Carried(block.get()));
        kind = kinds.register("light", () -> BlockEntityType.Builder.of(LightEntity::new, block.get()).build(null));
        blocks.register(modBus);
        items.register(modBus);
        kinds.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(tab)) e.accept(item.get());
        });
    }

    public static BlockEntityType<LightEntity> kind() {
        return kind.get();
    }

    public static Item item() {
        return item.get();
    }

    /** Whoever holds one sees all the others. */
    public static boolean held(Player p) {
        return p != null && (p.getMainHandItem().is(item.get()) || p.getOffhandItem().is(item.get()));
    }

    @Override
    protected MapCodec<LightBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext who) {
        return who.isHoldingItem(item.get()) ? AIM : Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s, BlockGetter level, BlockPos at) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState s, BlockGetter level, BlockPos at) {
        return 1;
    }

    private static boolean author(Player p) {
        return p.isCreative() && p.hasPermissions(2);
    }

    /** It begins as the last one its author has made; sneaking, one puts many without a window each time. */
    @Override
    public void setPlacedBy(Level level, BlockPos at, BlockState s, LivingEntity by, ItemStack from) {
        if (!(by instanceof ServerPlayer p) || !(level.getBlockEntity(at) instanceof LightEntity l)) return;
        l.placed(p, from.has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA));
        if (author(p) && !p.isShiftKeyDown()) l.ask(p);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos at, BlockState s) {
        return new LightEntity(at, s);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack with, BlockState s, Level level, BlockPos at, Player by, InteractionHand hand, BlockHitResult hit) {
        if (!with.is(item.get()) || !author(by)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (by instanceof ServerPlayer p && level.getBlockEntity(at) instanceof LightEntity l) l.ask(p);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private static final class Carried extends BlockItem {
        Carried(Block of) {
            super(of, new Properties());
        }

        @Override
        public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("block.mce.light.about").withStyle(ChatFormatting.GRAY));
        }
    }
}
