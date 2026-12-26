package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.runtime.net.AssetPayloads;
import org.junit.jupiter.api.Test;

class SkinPickTest {
    @Test
    void slimArmsLeaveTwoColumnsEmpty() {
        assertTrue(SkinPick.slim(1, (x, y) -> x >= 54 ? 0 : 255));
        assertFalse(SkinPick.slim(1, (x, y) -> 255));
        assertTrue(SkinPick.slim(2, (x, y) -> x >= 108 ? 0 : 255));
        assertFalse(SkinPick.slim(2, (x, y) -> x >= 109 ? 0 : 255));
    }

    @Test
    void onlySquaresOfTheRightSizeAreSkins() {
        assertTrue(AssetPayloads.skinSize(64, 64));
        assertTrue(AssetPayloads.skinSize(128, 128));
        assertFalse(AssetPayloads.skinSize(64, 32));
        assertFalse(AssetPayloads.skinSize(100, 100));
        assertFalse(AssetPayloads.skinSize(0, 0));
    }
}
