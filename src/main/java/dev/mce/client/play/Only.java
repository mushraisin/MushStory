package dev.mce.client.play;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;

/** The blocks an author allows: one, a #tag, or any. */
final class Only {
    private Only() {}

    static boolean is(BlockState s, String only) {
        if (only == null || only.isEmpty()) return true;
        boolean tag = only.startsWith("#");
        ResourceLocation id = ResourceLocation.tryParse(tag ? only.substring(1) : only);
        if (id == null) return false;
        return tag
                ? s.is(TagKey.create(Registries.BLOCK, id))
                : BuiltInRegistries.BLOCK.getKey(s.getBlock()).equals(id);
    }
}
