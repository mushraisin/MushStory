package dev.mce.client.scene;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

/** The keys of the game that do nothing while a scene is watched. */
final class HeldKeys {
    private HeldKeys() {}

    static void quiet(Options o) {
        for (KeyMapping k : new KeyMapping[] {
            o.keyAttack,
            o.keyUse,
            o.keyPickItem,
            o.keyInventory,
            o.keyDrop,
            o.keySwapOffhand,
            o.keyTogglePerspective,
            o.keyChat,
            o.keyCommand
        }) {
            while (k.consumeClick()) {}
            k.setDown(false);
        }
        for (KeyMapping k : o.keyHotbarSlots) while (k.consumeClick()) {}
    }
}
