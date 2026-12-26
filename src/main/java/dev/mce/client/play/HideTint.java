package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.runtime.play.HideBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** It is dark in a wardrobe: what is seen from inside has less light (D110). */
final class HideTint {

    private HideTint() {}

    static void listen(IEventBus modBus) {
        modBus.addListener(RegisterColorHandlersEvent.Block.class, e -> {
            for (String wood : HideBlocks.WOODS)
                e.register((s, level, pos, i) -> i == 0 ? Tint.HIDE_DARK.now() : -1, BuiltInRegistries.BLOCK.get(id(wood)));
        });
        modBus.addListener(RegisterColorHandlersEvent.Item.class, e -> {
            for (String wood : HideBlocks.WOODS)
                e.register((s, i) -> i == 0 ? 0xFF000000 | Tint.HIDE_DARK.now() : -1, BuiltInRegistries.ITEM.get(id(wood)));
        });
    }

    private static ResourceLocation id(String wood) {
        return ResourceLocation.fromNamespaceAndPath("mce", wood + "_wardrobe");
    }
}
