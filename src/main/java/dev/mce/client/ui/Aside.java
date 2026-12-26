package dev.mce.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** A window the player has opened by themselves. It goes away when a scene begins, which would be hidden behind it. */
public interface Aside {
    static void close(Minecraft mc) {
        if (mc.player == null) return;
        // the server hears of it too: what was held or lay in the crafting cells comes back
        if (mc.screen instanceof Aside || mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
    }
}
