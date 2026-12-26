package dev.mce.runtime.npc;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How one works at a block (D118).
 *
 * @param every ticks between two times it is heard; the animation is as long
 * @param at the tick of the animation it is heard at
 */
record Works(String anim, Item item, SoundEvent sound, float volume, int every, int at, boolean dust) {
    static final Works USUAL = new Works("work_table", Items.AIR, SoundEvents.WOOD_HIT, 0.35f, 40, 12, false);

    private static final Works
            HAMMER = new Works("work_hammer", Items.IRON_AXE, SoundEvents.ANVIL_HIT, 0.5f, 24, 11, true),
            FARM = new Works("work_hoe", Items.IRON_HOE, SoundEvents.HOE_TILL, 0.6f, 36, 16, true),
            STIR = new Works("work_stir", Items.STICK, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 0.6f, 40, 10, false),
            COOK = new Works("work_stir", Items.STICK, SoundEvents.CAMPFIRE_CRACKLE, 0.7f, 40, 4, false),
            READ = new Works("read", Items.BOOK, SoundEvents.BOOK_PAGE_TURN, 0.7f, 120, 84, false),
            TABLE = new Works("work_table", Items.AIR, SoundEvents.WOOD_HIT, 0.35f, 40, 12, false);

    static Works of(BlockState s) {
        Block k = s.getBlock();
        if (k instanceof AnvilBlock || k instanceof SmithingTableBlock || k instanceof GrindstoneBlock) return HAMMER;
        if (k instanceof CropBlock || k instanceof FarmBlock) return FARM;
        if (k instanceof AbstractCauldronBlock || k instanceof BrewingStandBlock || k instanceof ComposterBlock)
            return STIR;
        if (k instanceof CampfireBlock || k instanceof AbstractFurnaceBlock) return COOK;
        if (k instanceof LecternBlock || k instanceof EnchantingTableBlock || k instanceof ChiseledBookShelfBlock)
            return READ;
        if (k instanceof CraftingTableBlock
                || k instanceof LoomBlock
                || k instanceof StonecutterBlock
                || k instanceof CartographyTableBlock) return TABLE;
        return USUAL;
    }

    /** What flies up from it. */
    ParticleOptions flies(BlockState s) {
        if (this == HAMMER) return ParticleTypes.CRIT;
        return dust ? new BlockParticleOption(ParticleTypes.BLOCK, s) : null;
    }
}
