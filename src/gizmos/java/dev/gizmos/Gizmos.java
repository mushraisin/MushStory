package dev.gizmos;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Another mod for the self-tests: an item whose colour is in a component of its own, a block that only a
 * renderer of its own draws, and an entity. MCE knows nothing about any of them.
 */
@Mod(Gizmos.ID)
public final class Gizmos {
    public static final String ID = "gizmos";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    private static final DeferredRegister<BlockEntityType<?>> DATA =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, ID);

    public static final Supplier<DataComponentType<Integer>> COLOR = COMPONENTS.register(
            "color",
            () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.INT)
                    .build());
    public static final Supplier<Item> GAUGE = ITEMS.register("gauge", () -> new Item(new Item.Properties()));
    public static final Supplier<Block> ORB = BLOCKS.register("orb", Orb::new);
    public static final Supplier<BlockEntityType<OrbData>> ORB_DATA = DATA.register(
            "orb", () -> BlockEntityType.Builder.of(OrbData::new, ORB.get()).build(null));
    public static final Supplier<EntityType<Drone>> DRONE = ENTITIES.register(
            "drone",
            () -> EntityType.Builder.of(Drone::new, MobCategory.MISC)
                    .sized(0.8f, 0.8f)
                    .build("drone"));

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final Supplier<MenuType<Press>> PRESS =
            MENUS.register("press", () -> new MenuType<>(Press::new, FeatureFlags.VANILLA_SET));

    public Gizmos(IEventBus bus) {
        MENUS.register(bus);
        ITEMS.register("orb", () -> new BlockItem(ORB.get(), new Item.Properties()));
        ITEMS.register(bus);
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        DATA.register(bus);
        COMPONENTS.register(bus);
    }

    static final class Orb extends Block implements EntityBlock {
        Orb() {
            super(BlockBehaviour.Properties.of().noOcclusion());
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.ENTITYBLOCK_ANIMATED;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos at, Player p, BlockHitResult hit) {
            if (!l.isClientSide)
                p.openMenu(new SimpleMenuProvider((id, inv, who) -> new Press(id, inv), Component.literal("Press")));
            return InteractionResult.sidedSuccess(l.isClientSide);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new OrbData(pos, state);
        }
    }

    public static final class OrbData extends BlockEntity {
        public int color = 0xFFFFFF;

        OrbData(BlockPos pos, BlockState state) {
            super(ORB_DATA.get(), pos, state);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider all) {
            if (tag.contains("color")) color = tag.getInt("color");
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider all) {
            tag.putInt("color", color);
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider all) {
            return saveCustomOnly(all);
        }

        @Override
        public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    public static final class Drone extends Entity {
        private static final EntityDataAccessor<Integer> TINT =
                SynchedEntityData.defineId(Drone.class, EntityDataSerializers.INT);

        Drone(EntityType<?> type, Level level) {
            super(type, level);
        }

        public int color() {
            return entityData.get(TINT);
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder b) {
            b.define(TINT, 0xFFFFFF);
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
            if (tag.contains("color")) entityData.set(TINT, tag.getInt("color"));
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
            tag.putInt("color", color());
        }
    }

    /** A window as many mods have one: larger than those of the game, with a slot that only looks at what is shown to it. */
    public static final class Press extends AbstractContainerMenu {
        private final SimpleContainer in = new SimpleContainer(3);

        Press(int id, Inventory inv) {
            super(PRESS.get(), id);
            addSlot(new Slot(in, 0, 50, 30));
            addSlot(new Slot(in, 1, 120, 30) {
                @Override
                public boolean mayPlace(ItemStack s) {
                    return false;
                }
            });
            addSlot(
                    new Slot(in, 2, 50, 66) { // a filter
                        @Override
                        public boolean mayPlace(ItemStack s) {
                            return false;
                        }

                        @Override
                        public boolean mayPickup(Player p) {
                            return false;
                        }
                    });
            for (int i = 0; i < 27; i++) addSlot(new Slot(inv, 9 + i, 20 + i % 9 * 18, 104 + i / 9 * 18));
            for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, 20 + i * 18, 162));
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player p) {
            if (slot == 2) in.setItem(2, getCarried().copyWithCount(1));
            else super.clicked(slot, button, type, p);
        }

        @Override
        public ItemStack quickMoveStack(Player p, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void removed(Player p) {
            super.removed(p);
            in.setItem(2, ItemStack.EMPTY); // only a picture
            clearContainer(p, in);
        }

        @Override
        public boolean stillValid(Player p) {
            return true;
        }
    }
}
