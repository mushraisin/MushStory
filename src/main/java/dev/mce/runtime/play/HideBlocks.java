package dev.mce.runtime.play;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Wardrobes of several kinds of wood (D110); their models are made by tools/make_wardrobes.py. */
public final class HideBlocks {
    public static final List<String> WOODS = List.of("oak", "spruce", "birch", "dark_oak", "mangrove", "cherry");

    private HideBlocks() {}

    /** For the hint: 0 nobody hides there, 1 a click is enough, 2 the player has to duck. */
    public static int how(BlockState s, List<String> blocks) {
        return HidePlace.how(s, blocks);
    }

    /** Where furniture is found by those who build. */
    public static final net.minecraft.resources.ResourceKey<CreativeModeTab> TAB = net.minecraft.resources.ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mce", "furniture"));

    public static void register(String modId, IEventBus modBus) {
        DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, modId);
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, modId);
        List<Supplier<Item>> all = Stream.concat(
                        Stream.of("spruce"), WOODS.stream().filter(w -> !w.equals("spruce")))
                .<Supplier<Item>>map(wood -> {
                    String id = wood + "_wardrobe";
                    var block = blocks.register(
                            id,
                            () -> new Wardrobe(BlockBehaviour.Properties.of()
                                    .strength(2.5f)
                                    .sound(SoundType.WOOD)
                                    .noOcclusion()
                                    .pushReaction(PushReaction.DESTROY)
                                    .ignitedByLava()));
                    return items.register(id, () -> new Thing(block.get()));
                })
                .toList();
        tabs.register(
                "furniture",
                () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.mce.furniture"))
                        .icon(() -> new ItemStack(all.get(0).get()))
                        .displayItems((params, out) -> all.forEach(i -> out.accept(i.get())))
                        .build());
        blocks.register(modBus);
        items.register(modBus);
        tabs.register(modBus);
    }

    private static final class Thing extends BlockItem {
        Thing(Block of) {
            super(of, new Properties());
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("block.mce.wardrobe.about").withStyle(ChatFormatting.GRAY));
        }
    }
}
