package dev.mce.client.menu;

import net.minecraft.client.Minecraft;

/**
 * The main menu is laid out once for every window (D75): it does not follow the interface scale of the player,
 * so at least 240 units of height are always there and as much of the picture is covered everywhere.
 */
public final class MenuScale {
    private MenuScale() {}

    public static void own(Minecraft mc) {
        set(mc, 0);
    }

    public static void back(Minecraft mc) {
        set(mc, mc.options.guiScale().get());
    }

    private static void set(Minecraft mc, int chosen) {
        mc.getWindow().setGuiScale(mc.getWindow().calculateScale(chosen, mc.isEnforceUnicode()));
    }
}
