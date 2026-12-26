package dev.mce.runtime.play;

import com.mojang.serialization.MapCodec;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Fragments an author lays out by hand (D168): every player can take them once, and then no longer sees them. */
public final class FragmentBlock extends BaseEntityBlock {
    private static final MapCodec<FragmentBlock> CODEC = simpleCodec(p -> new FragmentBlock());
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 5, 13);
    private static final int MOST = 64;

    FragmentBlock() {
        super(BlockBehaviour.Properties.of()
                .noCollission()
                .noOcclusion()
                .noLootTable()
                .strength(-1, 3600000)
                .sound(SoundType.AMETHYST_CLUSTER)
                .pushReaction(PushReaction.DESTROY));
    }

    @Override
    protected MapCodec<FragmentBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE;
    }

    /** Only who builds has to hit it. */
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext who) {
        return who instanceof net.minecraft.world.phys.shapes.EntityCollisionContext c
                        && c.getEntity() instanceof Player p
                        && !p.isCreative()
                ? net.minecraft.world.phys.shapes.Shapes.empty()
                : SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos at) {
        return !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty();
    }

    @Override
    protected BlockState updateShape(
            BlockState s, Direction side, BlockState other, LevelAccessor level, BlockPos at, BlockPos from) {
        return s.canSurvive(level, at) ? s : Blocks.AIR.defaultBlockState();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos at, BlockState s) {
        return new Lying(at, s);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Fragments.lying(), Lying::tick);
    }

    /** One more with every click of the one who builds. */
    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack s, BlockState state, Level level, BlockPos at, Player p, InteractionHand hand, BlockHitResult hit) {
        if (!Fragments.is(s) || !p.isCreative() || !(level.getBlockEntity(at) instanceof Lying l))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) l.more();
        level.playSound(p, at, SoundType.AMETHYST_CLUSTER.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1.2f);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** What lies there and who has already taken it. */
    public static final class Lying extends BlockEntity {
        private int count = 1;
        private final Set<UUID> taken = new HashSet<>();

        Lying(BlockPos at, BlockState s) {
            super(Fragments.lying(), at, s);
        }

        public int count() {
            return count;
        }

        public boolean taken(Player by) {
            return taken.contains(by.getUUID());
        }

        /** What is laid out anew is there for everybody again. */
        private void more() {
            count = Math.min(MOST, count + 1);
            taken.clear();
            changed();
        }

        private void changed() {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        private static void tick(Level level, BlockPos at, BlockState s, Lying l) {
            if (level.getGameTime() % 4 != 0) return;
            Vec3 on = Vec3.atBottomCenterOf(at);
            for (Player one : level.players())
                if (one instanceof ServerPlayer p
                        && ScatterRun.near(p, on)
                        && !p.gameMode.isCreative()
                        && !p.isSpectator()
                        && p.isAlive()
                        && !OwnRun.busy(p)
                        && l.taken.add(p.getUUID())) {
                    Fragments.gain(p, l.count, List.of(on.add(0, 0.15, 0)));
                    l.changed();
                }
        }

        @Override
        protected void saveAdditional(CompoundTag to, HolderLookup.Provider all) {
            to.putInt("count", count);
            ListTag who = new ListTag();
            taken.forEach(u -> who.add(NbtUtils.createUUID(u)));
            to.put("taken", who);
        }

        @Override
        protected void loadAdditional(CompoundTag from, HolderLookup.Provider all) {
            count = Math.clamp(from.getInt("count"), 1, MOST);
            taken.clear();
            for (Tag t : from.getList("taken", Tag.TAG_INT_ARRAY))
                taken.add(UUIDUtil.uuidFromIntArray(((net.minecraft.nbt.IntArrayTag) t).getAsIntArray()));
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider all) {
            return saveCustomOnly(all);
        }

        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    /** In the hand of one who builds it lays pieces out. */
    static final class Piece extends BlockItem {
        Piece(Block of) {
            super(of, new Properties());
        }

        @Override
        public InteractionResult place(BlockPlaceContext on) {
            return on.getPlayer() != null && on.getPlayer().isCreative() ? super.place(on) : InteractionResult.PASS;
        }

        @Override
        public String getDescriptionId() {
            return getOrCreateDescriptionId();
        }

        @Override
        public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.mce.fragment.about").withStyle(ChatFormatting.GRAY));
        }
    }
}
