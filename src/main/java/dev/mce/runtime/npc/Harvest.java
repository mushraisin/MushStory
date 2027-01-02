package dev.mce.runtime.npc;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Taking and putting down that goes on for ever (D221): the world stays as the author has built it. */
final class Harvest {
    private Harvest() {}

    private static List<Entity> things(ServerLevel level, BlockPos at) {
        Vec3 v = Uses.surface(level, at);
        return level.getEntities((Entity) null, new AABB(v, v).inflate(0.9), e -> !DeedWorld.of(e).isEmpty());
    }

    /** It is a chest or the like: the thing goes in there, but nobody finds it, or it would be made out of nothing. */
    static boolean into(ServerLevel level, BlockPos at) {
        var b = level.getBlockEntity(at);
        return b instanceof Container || b instanceof EnderChestBlockEntity;
    }

    /** One of these lies there already. */
    static boolean lies(ServerLevel level, BlockPos at, ItemStack s) {
        return things(level, at).stream().anyMatch(e -> DeedWorld.of(e).is(s.getItem()));
    }

    /** What lies there; a ripe crop, which begins to grow anew; else one like the block, which stays. */
    static ItemStack take(ServerLevel level, BlockPos at, Optional<ResourceLocation> item, String where) {
        ItemStack named = NpcHeld.stack(item);
        if (things(level, at).stream().anyMatch(e -> named.isEmpty() || DeedWorld.of(e).is(named.getItem())))
            return DeedWorld.take(level, at, item, where);
        BlockState s = level.getBlockState(at);
        if (s.getBlock() instanceof CropBlock crop) {
            List<ItemStack> drops = Block.getDrops(crop.getStateForAge(crop.getMaxAge()), level, at, null);
            if (crop.isMaxAge(s)) {
                level.levelEvent(2001, at, Block.getId(s));
                DeedWorld.world().change(level, at, where, () -> level.setBlock(at, crop.getStateForAge(0), Block.UPDATE_ALL));
            }
            if (!named.isEmpty()) return named;
            return drops.stream()
                    .filter(d -> !d.is(crop.getCloneItemStack(level, at, s).getItem()) || drops.size() == 1)
                    .findFirst()
                    .orElseGet(() -> crop.getCloneItemStack(level, at, s))
                    .copyWithCount(1);
        }
        DeedWorld.sound(level, at, SoundEvents.ITEM_PICKUP, 0.4f);
        return named.isEmpty() ? new ItemStack(s.getBlock().asItem()) : named;
    }
}
