package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import dev.mce.MceServices;
import dev.mce.data.model.Money;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Inventories;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Fragments as things of the game (D168): how many each player has, the item, and pieces laid out by hand. */
public final class Fragments {
    private static Supplier<Item> item;
    static Supplier<Block> block;
    static Supplier<BlockEntityType<FragmentBlock.Lying>> lying;
    private static Supplier<AttachmentType<Integer>> has;

    private Fragments() {}

    public static void register(String modId, IEventBus modBus, IEventBus bus) {
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, modId);
        DeferredRegister<BlockEntityType<?>> kinds = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, modId);
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, modId);
        DeferredRegister<AttachmentType<?>> attached =
                DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, modId);
        block = blocks.register("fragment", FragmentBlock::new);
        item = items.register("fragment", () -> new FragmentBlock.Piece(block.get()));
        lying = kinds.register(
                "fragment",
                () -> BlockEntityType.Builder.of(FragmentBlock.Lying::new, block.get())
                        .build(null));
        has = attached.register("fragments", () -> AttachmentType.builder(() -> 0)
                .serialize(Codec.INT)
                .copyOnDeath()
                .sync((of, to) -> of == to && told(to), ByteBufCodecs.VAR_INT)
                .build());
        if (dev.mce.core.Ready.here()) tabs.register(
                "fragments",
                () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.mce.fragments"))
                        .icon(() -> new ItemStack(item.get()))
                        .displayItems((params, out) -> out.accept(item.get()))
                        .build());
        blocks.register(modBus);
        items.register(modBus);
        kinds.register(modBus);
        tabs.register(modBus);
        attached.register(modBus);
        bus.addListener(ItemEntityPickupEvent.Pre.class, Fragments::onPickup);
    }

    /** Not to one without a client of its own, as the game tests have. */
    private static boolean told(ServerPlayer to) {
        return to.connection != null && to.connection.hasChannel(SyncAttachmentsPayload.TYPE);
    }

    public static Item item() {
        return item.get();
    }

    public static BlockEntityType<FragmentBlock.Lying> lying() {
        return lying.get();
    }

    public static boolean is(ItemStack s) {
        return s.is(item.get());
    }

    /** How many are in the purse; both sides know it. */
    public static int in(Player p) {
        return p.getData(has);
    }

    static void set(ServerPlayer p, int many) {
        p.setData(has, Math.max(0, many));
    }

    /** The player has a purse; without it fragments are things like all others. */
    public static boolean kept(ServerPlayer p) {
        return MceServices.get().progress().own("purse").of(p.getUUID(), "") != null;
    }

    /**
     * The player gets some, and sees them come.
     *
     * @param from the places they come from, or none
     */
    public static void gain(ServerPlayer p, int many, List<Vec3> from) {
        if (many <= 0) return;
        if (!kept(p)) {
            Inventories.things(p, Money.ITEM, many);
            return;
        }
        set(p, in(p) + many);
        tell(p, many, from);
    }

    /** @return how many were there to be taken */
    public static int take(ServerPlayer p, int many) {
        int n = Math.min(many, in(p));
        if (n <= 0) return 0;
        set(p, in(p) - n);
        tell(p, -n, List.of());
        return n;
    }

    private static void tell(ServerPlayer p, int many, List<Vec3> from) {
        JsonObject o = new JsonObject();
        o.addProperty("gain", many);
        o.addProperty("total", in(p));
        o.add("from", OwnRun.json(from));
        MceNetwork.send(p, new PlayPayloads.Told("purse", true, o.toString()));
    }

    /** What others have thrown goes into the purse, also when the pockets are full. */
    private static void onPickup(ItemEntityPickupEvent.Pre e) {
        var lies = e.getItemEntity();
        if (!(e.getPlayer() instanceof ServerPlayer p) || !is(lies.getItem()) || p.isCreative()) return;
        if (lies.hasPickUpDelay() || !kept(p)) return;
        e.setCanPickup(TriState.FALSE);
        gain(p, lies.getItem().getCount(), List.of(lies.position()));
        lies.discard();
    }

    /** What lies here lies on something: right on the top of it. In a house its floor is nearer than the roof. Null: nothing near. */
    static Vec3 ground(ServerLevel level, Vec3 near, int far) {
        BlockPos at = BlockPos.containing(near);
        for (int i = 0; i <= far * 2; i++) {
            BlockPos b = at.above(i % 2 == 0 ? -i / 2 : (i + 1) / 2);
            if (!level.isLoaded(b)) return null;
            var here = level.getBlockState(b);
            var under = level.getBlockState(b.below()).getCollisionShape(level, b.below());
            if (under.isEmpty() || !here.getCollisionShape(level, b).isEmpty() || !here.getFluidState().isEmpty()) continue;
            return new Vec3(near.x, b.getY() - 1 + under.max(Direction.Axis.Y), near.z);
        }
        return null;
    }
}
