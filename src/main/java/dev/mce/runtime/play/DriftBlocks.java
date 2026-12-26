package dev.mce.runtime.play;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sand and ash that lie in layers, as snow does (D135). */
public final class DriftBlocks {
    private static Supplier<Block> sand, ash;

    private DriftBlocks() {}

    static Block sand() {
        return sand.get();
    }

    static Block ash() {
        return ash.get();
    }

    public static void register(String modId, IEventBus modBus) {
        DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, modId);
        DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, modId);
        sand = blocks.register("sand_layer", () -> new Layer(look(MapColor.SAND, SoundType.SAND)));
        ash = blocks.register("ash_layer", () -> new Layer(look(MapColor.COLOR_GRAY, SoundType.SAND)));
        Supplier<Item> sandItem = items.register("sand_layer", () -> new BlockItem(sand.get(), new Item.Properties())),
                ashItem = items.register("ash_layer", () -> new BlockItem(ash.get(), new Item.Properties()));
        blocks.register(modBus);
        items.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (!e.getTabKey().equals(CreativeModeTabs.NATURAL_BLOCKS)) return;
            e.accept(sandItem.get());
            e.accept(ashItem.get());
        });
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, e -> {
            if (e.getLevel() instanceof ServerLevel level) Drifts.of(level).tick(level);
        });
    }

    private static BlockBehaviour.Properties look(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of()
                .mapColor(color)
                .replaceable()
                .forceSolidOff()
                .strength(0.2f)
                .sound(sound)
                .isViewBlocking((s, level, at) -> s.getValue(SnowLayerBlock.LAYERS) >= 8)
                .pushReaction(PushReaction.DESTROY);
    }

    /** Light does not melt it. */
    private static final class Layer extends SnowLayerBlock {
        Layer(Properties how) {
            super(how);
        }

        @Override
        protected void randomTick(BlockState s, ServerLevel level, BlockPos at, RandomSource random) {}
    }
}
