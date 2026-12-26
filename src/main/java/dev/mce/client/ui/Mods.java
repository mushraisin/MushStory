package dev.mce.client.ui;

import net.minecraft.client.gui.screens.Screen;

/** Shift and Ctrl while the mouse works; a self-test holds them through a property, not the keyboard. */
public final class Mods {
    public static final String HELD = "mce.selftest.held.";

    private Mods() {}

    public static boolean shift() {
        return Screen.hasShiftDown() || Boolean.getBoolean(HELD + "shift");
    }

    public static boolean ctrl() {
        return Screen.hasControlDown() || Boolean.getBoolean(HELD + "ctrl");
    }
}
