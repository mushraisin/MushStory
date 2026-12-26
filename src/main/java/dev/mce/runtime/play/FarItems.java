package dev.mce.runtime.play;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A radio, a phone, a mirror (D105), a map (D106) and a camera (D173) to have in the hand; the client opens them. */
public final class FarItems {
    private FarItems() {}

    public static void register(String modId, IEventBus modBus) {
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, modId);
        List<Supplier<Item>> all = Stream.of("radio", "phone", "mirror", "map", "camera")
                .<Supplier<Item>>map(id -> items.register(id, Device::new))
                .toList();
        tabs.register(
                "devices",
                () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.mce.devices"))
                        .icon(() -> new ItemStack(all.get(0).get()))
                        .displayItems((params, out) -> all.forEach(i -> out.accept(i.get())))
                        .build());
        items.register(modBus);
        tabs.register(modBus);
    }

    private static final class Device extends Item {
        Device() {
            super(new Properties().stacksTo(1));
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".about").withStyle(ChatFormatting.GRAY));
        }
    }
}
