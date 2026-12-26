package dev.mce.runtime.play;

import com.mojang.serialization.Codec;
import dev.mce.MceServices;
import dev.mce.data.model.Handlight;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.bag.Loops;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Lights for the hand and what they are filled with (D111). */
public final class Handlights {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "mce");

    /** How much is left in a light of the mod, 0 to 1. */
    static final Supplier<DataComponentType<Float>> LEFT = COMPONENTS.register(
            "left",
            () -> DataComponentType.<Float>builder()
                    .persistent(Codec.floatRange(0, 1))
                    .networkSynchronized(ByteBufCodecs.FLOAT)
                    .build());
    /** It gives light now. */
    static final Supplier<DataComponentType<Boolean>> LIT = COMPONENTS.register(
            "lit",
            () -> DataComponentType.<Boolean>builder()
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL)
                    .build());
    /** From where a light works that no story has said anything about. */
    static final String ANYWHERE = "mce:hands";
    /** The same for a block that gives light only on the belt. */
    static final String BELT = "mce:belt";

    private Handlights() {}

    public static void register(String modId, IEventBus modBus) {
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, modId);
        List<Supplier<Item>> all = Stream.concat(
                        Stream.of("flashlight", "oil_lamp", "candle")
                                .<Supplier<Item>>map(id -> items.register(id, Light::new)),
                        Stream.concat(
                                Stream.of("camcorder", "spirit_glass", "scanner")
                                        .<Supplier<Item>>map(id -> items.register(id, Lenses.Device::new)),
                                Stream.of("battery", "oil").<Supplier<Item>>map(id -> items.register(id, Fuel::new))))
                .toList();
        tabs.register(
                "lights",
                () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.mce.lights"))
                        .icon(() -> new ItemStack(all.get(1).get()))
                        .displayItems((params, out) -> all.forEach(i -> out.accept(i.get())))
                        .build());
        COMPONENTS.register(modBus);
        items.register(modBus);
        tabs.register(modBus);
    }

    public static boolean own(ItemStack s) {
        return s.getItem() instanceof Light;
    }

    public static boolean lit(ItemStack s) {
        return s.getItem() instanceof Charged && s.getOrDefault(LIT.get(), false);
    }

    /** It as it looks while it is put out. */
    public static ItemStack out(ItemStack s) {
        if (!lit(s)) return s;
        ItemStack t = s.copy();
        t.set(LIT.get(), false);
        return t;
    }

    static double left(ItemStack s) {
        return s.getOrDefault(LEFT.get(), 1f);
    }

    static ResourceLocation id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem());
    }

    private static OwnRun<?> run(UUID who, ItemStack s) {
        return MceServices.get().progress().own("handlight").of(who, id(s).toString());
    }

    /** The lights of the mod need no story. */
    public static void tick(ServerPlayer p) {
        for (ItemStack s : worn(p))
            if (own(s) && run(p.getUUID(), s) == null)
                MceServices.get().progress().own(p, Handlight.usual(id(s)), ANYWHERE);
        for (ItemStack s : hanging(p))
            if (Loops.shines(s) > 0 && run(p.getUUID(), s) == null)
                MceServices.get().progress().own(p, Handlight.hung(id(s), Loops.shines(s)), BELT);
    }

    static List<ItemStack> hanging(ServerPlayer p) {
        return Carried.of(p).lights(p.getInventory());
    }

    /** What may give light: in the hands and on the belt (D154). */
    private static List<ItemStack> worn(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>(hanging(p));
        p.getHandSlots().forEach(out::add);
        return out;
    }

    /** How light the light in the hands makes it, 0 to 15. */
    public static int light(ServerPlayer p) {
        for (ItemStack s : worn(p))
            if (!s.isEmpty() && run(p.getUUID(), s) instanceof HandlightRun r && r.shines())
                return 6 + (int) Math.round(8 * Math.min(1, r.left() * 3));
        return 0;
    }

    /** The light in the hands of this player reaches that point. */
    public static boolean falls(ServerPlayer p, Vec3 at) {
        for (ItemStack s : worn(p))
            if (!s.isEmpty() && run(p.getUUID(), s) instanceof HandlightRun r && r.falls(p, at)) return true;
        return false;
    }

    /** For conditions: something in the hands gives light. */
    public static boolean shines(UUID who) {
        boolean[] any = {false};
        MceServices.get().progress().own("handlight").each(who, r -> any[0] |= ((HandlightRun) r).shines());
        return any[0];
    }

    /** Right click with something in the hand. @return whether it was for a light */
    static boolean onUse(ServerPlayer p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        return !s.isEmpty()
                && !own(s)
                && run(p.getUUID(), s) instanceof HandlightRun r
                && r.what.full().fuel().isPresent()
                && r.fill(p, s);
    }

    /** Some of it that the player has; in creative mode there is always some. */
    static ItemStack fuel(ServerPlayer p, ResourceLocation id, ItemStack not) {
        Item fuel = BuiltInRegistries.ITEM.get(id);
        if (p.hasInfiniteMaterials()) return new ItemStack(fuel);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack in = p.getInventory().getItem(i);
            if (in.is(fuel) && in != not) return in;
        }
        return ItemStack.EMPTY;
    }

    private static class Fuel extends Item {
        Fuel() {
            super(new Properties().stacksTo(16));
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".about").withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class Light extends Charged {
        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player who, InteractionHand hand) {
            ItemStack s = who.getItemInHand(hand);
            if (who instanceof ServerPlayer p && run(p.getUUID(), s) instanceof HandlightRun r) r.use(p, s);
            return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
        }
    }

    /** What is left in it is shown under it. */
    abstract static class Charged extends Item {
        Charged() {
            super(new Properties().stacksTo(1));
        }

        /** What is left changes all the time; the hand does not take it anew for that. */
        @Override
        public boolean shouldCauseReequipAnimation(ItemStack was, ItemStack now, boolean slot) {
            return slot || !was.is(now.getItem());
        }

        @Override
        public boolean isBarVisible(ItemStack s) {
            return left(s) < 0.995;
        }

        @Override
        public int getBarWidth(ItemStack s) {
            return (int) Math.round(13 * left(s));
        }

        @Override
        public int getBarColor(ItemStack s) {
            return Mth.hsvToRgb((float) (0.02 + 0.12 * left(s)), 0.75f, 1);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".about").withStyle(ChatFormatting.GRAY));
        }
    }
}
