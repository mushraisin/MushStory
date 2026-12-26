package dev.mce.runtime.npc;

import net.minecraft.nbt.CompoundTag;

/** Somebody else says what a character does for a while, a talk for example (D147). */
public interface Directed {
    /** Once a tick; false when it is free again. */
    boolean tick();

    /** Its legs do what the talk says, so it does nothing of its own. */
    boolean holds();

    /** Where it looks, after everything else had its say. */
    void look();

    /** What it only holds for the talk is not saved with it. */
    void saved(CompoundTag tag);
}
