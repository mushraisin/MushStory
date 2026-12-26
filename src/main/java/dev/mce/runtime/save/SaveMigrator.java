package dev.mce.runtime.save;

import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;

/**
 * Brings saved story progress to the current version, one {@code vN -> vN+1} step at a time
 * (D18). Steps get a copy, so the original can be backed up.
 */
final class SaveMigrator {
    static final String KEY = "schemaVersion";
    /** Step {@code i} converts version {@code i + 1} to {@code i + 2}. Empty while the format is at 1. */
    private static final List<UnaryOperator<CompoundTag>> STEPS = List.of();

    static final int VERSION = STEPS.size() + 1;

    private final List<UnaryOperator<CompoundTag>> steps;

    SaveMigrator(List<UnaryOperator<CompoundTag>> steps) {
        this.steps = steps;
    }

    static SaveMigrator standard() {
        return new SaveMigrator(STEPS);
    }

    /** The same tag when it is current already, otherwise a converted copy. */
    CompoundTag migrate(CompoundTag tag) {
        int target = steps.size() + 1;
        int version = tag.contains(KEY) ? tag.getInt(KEY) : 1;
        if (version == target) return tag;
        if (version < 1 || version > target) {
            throw new IllegalStateException("version " + version + ", this MCE reads 1 to " + target);
        }
        CompoundTag out = tag.copy();
        for (int at = version; at < target; at++) {
            out = steps.get(at - 1).apply(out);
            out.putInt(KEY, at + 1);
        }
        return out;
    }
}
