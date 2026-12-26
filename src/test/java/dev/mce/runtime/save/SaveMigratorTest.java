package dev.mce.runtime.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class SaveMigratorTest {
    private static CompoundTag version(int v) {
        CompoundTag t = new CompoundTag();
        t.putInt(SaveMigrator.KEY, v);
        t.putString("log", "");
        return t;
    }

    private final SaveMigrator three = new SaveMigrator(List.of(
            t -> {
                t.putString("log", t.getString("log") + "a");
                return t;
            },
            t -> {
                t.putString("log", t.getString("log") + "b");
                return t;
            }));

    @Test
    void runsOnlyTheMissingStepsInOrder() {
        CompoundTag one = version(1);
        assertEquals("ab", three.migrate(one).getString("log"));
        assertEquals(3, three.migrate(one).getInt(SaveMigrator.KEY));
        assertEquals("", one.getString("log"), "the original is left alone for the backup");
        assertEquals("b", three.migrate(version(2)).getString("log"));
    }

    @Test
    void currentSavesPassAndNewerOnesAreRefused() {
        CompoundTag now = version(3);
        assertSame(now, three.migrate(now));
        assertThrows(IllegalStateException.class, () -> three.migrate(version(4)));
        assertFalse(
                SaveMigrator.standard().migrate(version(SaveMigrator.VERSION)).isEmpty());
    }
}
