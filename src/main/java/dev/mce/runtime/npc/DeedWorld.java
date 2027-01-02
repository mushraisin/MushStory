package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.model.Errand.How;
import dev.mce.runtime.story.StoryWorld;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What changes in the world when a character does something there (D118); a story that begins anew takes it back. */
final class DeedWorld {
    private DeedWorld() {}

    static StoryWorld world() {
        return MceServices.get().progress().world();
    }

    static void sound(ServerLevel level, BlockPos at, SoundEvent s, float volume) {
        level.playSound(null, at, s, SoundSource.BLOCKS, volume, 0.95f + level.random.nextFloat() * 0.1f);
    }

    /** Where the hand goes. */
    static Vec3 place(ServerLevel level, BlockPos at, How how) {
        return how == How.TAKE || how == How.PUT ? Uses.surface(level, at) : at.getCenter();
    }

    static boolean fire(ServerLevel level, BlockPos at) {
        Block k = level.getBlockState(at).getBlock();
        return k instanceof CampfireBlock || k instanceof AbstractCandleBlock;
    }

    static ItemStack lighter() {
        return Items.FLINT_AND_STEEL.getDefaultInstance();
    }

    static void light(ServerLevel level, BlockPos at, boolean on, String where) {
        BlockState s = level.getBlockState(at);
        boolean fire = fire(level, at);
        if (!s.hasProperty(BlockStateProperties.LIT)) {
            world().lamp(level, at, where, !on);
            sound(level, at, SoundEvents.LANTERN_HIT, 0.7f);
            return;
        }
        if (s.getValue(BlockStateProperties.LIT) == on) return;
        world().change(
                        level,
                        at,
                        where,
                        () -> level.setBlock(at, s.setValue(BlockStateProperties.LIT, on), Block.UPDATE_ALL));
        sound(
                level,
                at,
                !fire ? SoundEvents.LEVER_CLICK : on ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.CANDLE_EXTINGUISH,
                0.9f);
        Vec3 v = at.getCenter();
        if (fire && !on) level.sendParticles(ParticleTypes.SMOKE, v.x, v.y, v.z, 8, 0.1, 0.1, 0.1, 0.01);
    }

    static void use(ServerLevel level, BlockPos at, NpcEntity npc, String where) {
        BlockState s = level.getBlockState(at);
        world().change(level, at, where, () -> {
            switch (s.getBlock()) {
                case DoorBlock d -> d.setOpen(npc, level, s, at, !s.getValue(DoorBlock.OPEN));
                case LeverBlock l -> {
                    l.pull(s, level, at, null);
                    sound(level, at, SoundEvents.LEVER_CLICK, 0.4f);
                }
                case ButtonBlock b -> b.press(s, level, at, null);
                case FenceGateBlock g -> {
                    boolean open = !s.getValue(BlockStateProperties.OPEN);
                    level.setBlock(at, s.setValue(BlockStateProperties.OPEN, open), 10);
                    sound(level, at, open ? g.openSound : g.closeSound, 1);
                }
                default -> {
                    if (!s.hasProperty(BlockStateProperties.OPEN)) return;
                    boolean open = !s.getValue(BlockStateProperties.OPEN);
                    level.setBlock(at, s.setValue(BlockStateProperties.OPEN, open), Block.UPDATE_ALL);
                    sound(level, at, open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, 1);
                }
            }
        });
    }

    /** The lid of a chest, the front of a barrel; what other mods have is only touched. */
    static void lid(ServerLevel level, BlockPos at, boolean open) {
        BlockState s = level.getBlockState(at);
        Block k = s.getBlock();
        SoundEvent heard = null;
        if (k instanceof AbstractChestBlock<?> || k instanceof ShulkerBoxBlock) {
            level.blockEvent(at, k, 1, open ? 1 : 0);
            heard = k instanceof ShulkerBoxBlock
                    ? open ? SoundEvents.SHULKER_BOX_OPEN : SoundEvents.SHULKER_BOX_CLOSE
                    : k instanceof EnderChestBlock
                            ? open ? SoundEvents.ENDER_CHEST_OPEN : SoundEvents.ENDER_CHEST_CLOSE
                            : open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE;
        } else if (k instanceof BarrelBlock) {
            level.setBlock(at, s.setValue(BarrelBlock.OPEN, open), Block.UPDATE_ALL);
            heard = open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE;
        }
        if (heard != null) sound(level, at, heard, 0.5f);
    }

    static void sounds(ServerLevel level, BlockPos at, Works w) {
        sound(level, at, w.sound(), w.volume());
        BlockState s = level.getBlockState(at);
        var flies = w.flies(s);
        Vec3 v = Uses.surface(level, at);
        if (flies != null) level.sendParticles(flies, v.x, v.y + 0.05, v.z, 6, 0.12, 0.03, 0.12, 0.08);
    }

    // --- things ---

    static ItemStack of(Entity e) {
        return switch (e) {
            case ItemEntity i -> i.getItem();
            case ItemFrame f -> f.getItem();
            case Display.ItemDisplay d -> d.getSlot(0).get();
            default -> ItemStack.EMPTY;
        };
    }

    /** The nearest thing that lies there; the block itself when nothing does and nothing else is said. */
    static ItemStack take(ServerLevel level, BlockPos at, Optional<ResourceLocation> item, String where) {
        Vec3 v = Uses.surface(level, at);
        List<Entity> there = level.getEntities((Entity) null, new AABB(v, v).inflate(0.9), e -> !of(e).isEmpty());
        ItemStack named =
                item.map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i))).orElse(ItemStack.EMPTY);
        Entity e = there.stream()
                .filter(x -> named.isEmpty() || of(x).is(named.getItem()))
                .min(Comparator.comparingDouble(x -> x.distanceToSqr(v)))
                .orElse(null);
        sound(level, at, SoundEvents.ITEM_PICKUP, 0.4f);
        if (e != null) {
            ItemStack s = of(e).copyWithCount(1);
            world().takes(e, where);
            if (e instanceof ItemFrame f) f.setItem(ItemStack.EMPTY);
            else world().taken(e);
            return s;
        }
        if (named.isEmpty()) return lift(level, at, where);
        // the very block that is meant goes with them, also when it stands on the one that was shown
        for (BlockPos b : new BlockPos[] {at, at.above()})
            if (itself(level, b).is(named.getItem())) return lift(level, b, where);
        return named;
    }

    /** The block as a thing, with all that was set in it. */
    private static ItemStack itself(ServerLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        if (s.isAir()) return ItemStack.EMPTY;
        ItemStack out = s.getBlock().getCloneItemStack(level, at, s).copyWithCount(1);
        BlockEntity inside = level.getBlockEntity(at);
        if (!out.isEmpty() && inside != null) inside.saveToItem(out, level.registryAccess());
        return out;
    }

    /** It stands there no longer; what it held goes along and does not fall out. */
    private static ItemStack lift(ServerLevel level, BlockPos at, String where) {
        BlockState s = level.getBlockState(at);
        ItemStack out = itself(level, at);
        if (out.isEmpty()) return out;
        Runnable away = () -> {
            Clearable.tryClear(level.getBlockEntity(at));
            level.setBlock(at, s.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
        };
        // both halves of what is two blocks high come back when the story begins anew
        boolean tall = s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
        BlockPos other = tall && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                ? at.below()
                : at.above();
        world().change(level, at, where, tall ? () -> world().change(level, other, where, away) : away);
        return out;
    }

    /** A block stands there then, everything else lies flat. */
    static void put(ServerLevel level, BlockPos at, ItemStack s, float yaw, String where) {
        BlockPos on = Uses.top(level, at) > 0.95 ? at.above() : at;
        if (s.getItem() instanceof BlockItem b && level.getBlockState(on).canBeReplaced()) {
            BlockState put = b.getBlock().defaultBlockState();
            if (put.canSurvive(level, on)) {
                world().change(level, on, where, () -> level.setBlock(on, put, Block.UPDATE_ALL));
                sound(level, on, put.getSoundType(level, on, null).getPlaceSound(), 0.8f);
                return;
            }
        }
        Vec3 v = Uses.surface(level, at);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", EntityType.getKey(EntityType.ITEM_DISPLAY).toString());
        tag.put("item", s.save(level.registryAccess()));
        tag.putString("item_display", "fixed");
        CompoundTag shape = new CompoundTag();
        shape.put("translation", floats(0, 0.016f, 0));
        shape.put("scale", floats(0.5f, 0.5f, 0.5f));
        shape.put("left_rotation", floats(-0.70710677f, 0, 0, 0.70710677f)); // on its back
        shape.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", shape);
        Entity e = EntityType.loadEntityRecursive(tag, level, x -> {
            x.moveTo(v.x, v.y, v.z, yaw + 180, 0);
            return x;
        });
        if (e == null) return;
        world().lies(e, where);
        level.addFreshEntity(e);
        sound(level, at, SoundEvents.ITEM_FRAME_ADD_ITEM, 0.7f);
    }

    private static ListTag floats(float... all) {
        ListTag out = new ListTag();
        for (float f : all) out.add(FloatTag.valueOf(f));
        return out;
    }
}
