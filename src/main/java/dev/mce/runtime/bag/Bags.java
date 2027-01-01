package dev.mce.runtime.bag;

import dev.mce.data.model.Bag;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** The backpacks and what the game has to know about them (D102). */
public final class Bags {
    private static final DeferredRegister<AttachmentType<?>> ATTACHED =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "mce");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "mce");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mce");
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "mce");

    public static final Supplier<AttachmentType<Carried>> CARRIED = ATTACHED.register(
            "carried",
            () -> AttachmentType.builder(Carried::new)
                    .serialize(Carried.CODEC)
                    .sync((of, to) -> told(to), ByteBufCodecs.fromCodecWithRegistries(Carried.CODEC))
                    .build());
    static final Supplier<DataComponentType<List<Packed>>> PACKED = COMPONENTS.register(
            "packed",
            () -> DataComponentType.<List<Packed>>builder()
                    .persistent(Packed.CODEC.listOf())
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Packed.CODEC.listOf()))
                    .build());

    private Bags() {}

    /** Not to one without a client of its own, as the game tests have. */
    private static boolean told(ServerPlayer to) {
        return to.connection != null && to.connection.hasChannel(SyncAttachmentsPayload.TYPE);
    }

    public static void register(IEventBus modBus, IEventBus bus) {
        List<Supplier<Item>> all = new ArrayList<>();
        all.add(pack("satchel", 4, 3, Bag.Look.CLOTH));
        all.add(pack("backpack", 6, 4, Bag.Look.LEATHER));
        all.add(pack("hunter_backpack", 7, 5, Bag.Look.HUNTER));
        all.add(pack("traveller_backpack", 9, 6, Bag.Look.TRAVELLER));
        all.add(belt("rope_belt", 0, 1, 0, 0));
        all.add(belt("leather_belt", 1, 1, 0, 0));
        all.add(belt("traveller_belt", 1, 1, 1, 1));
        all.add(belt("strap", 0, 0, 0, 0));
        if (dev.mce.core.Ready.here()) TABS.register(
                "bags",
                () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.mce.bags"))
                        .icon(() -> new ItemStack(all.get(1).get()))
                        .displayItems((params, out) -> all.forEach(i -> out.accept(i.get())))
                        .build());
        ATTACHED.register(modBus);
        COMPONENTS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(RegisterDataMapTypesEvent.class, e -> e.register(Size.MAP));
        bus.addListener(EventPriority.LOWEST, LivingDeathEvent.class, Bags::onDeath);
        bus.addListener(LivingDropsEvent.class, Bags::onDrops);
        bus.addListener(PlayerEvent.Clone.class, Bags::onClone);
    }

    private static Supplier<Item> pack(String name, int width, int height, Bag.Look look) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mce", name);
        return ITEMS.register(name, () -> new PackItem(new Bag.Pack(id, width, height, look)));
    }

    private static Supplier<Item> belt(String name, int weapons, int lights, int hidden, int slots) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mce", name);
        return ITEMS.register(name, () -> new BeltItem(new Bag.Belt(id, weapons, lights, hidden, slots)));
    }

    private static boolean keeps(net.minecraft.world.entity.player.Player p) {
        return p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
    }

    /** What is in a hidden slot is taken away before the game lets all fall. */
    private static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || keeps(p)) return;
        Carried c = Carried.of(p);
        List<ItemStack> kept = new ArrayList<>(c.hidden);
        for (int i = Carried.LONG; i < Carried.HAND; i++)
            if (c.loop(i) == Bag.Loop.HIDDEN && !p.getInventory().getItem(i).isEmpty())
                kept.add(p.getInventory().removeItemNoUpdate(i));
        c.hidden = kept;
    }

    private static void onDrops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || keeps(p)) return;
        Carried c = Carried.of(p);
        for (ItemStack s : List.of(c.back(), c.belt()))
            if (!s.isEmpty()) e.getDrops().add(new ItemEntity(p.level(), p.getX(), p.getY() + 0.5, p.getZ(), s));
        c.back(ItemStack.EMPTY);
        c.belt(ItemStack.EMPTY);
    }

    private static void onClone(PlayerEvent.Clone e) {
        if (!e.getOriginal().hasData(CARRIED)) return;
        Carried was = e.getOriginal().getData(CARRIED);
        if (!e.isWasDeath() || keeps(e.getOriginal())) {
            e.getEntity().setData(CARRIED, was);
            return;
        }
        Carried now = Carried.of(e.getEntity());
        now.sewn = was.sewn;
        now.hidden = was.hidden;
    }
}
