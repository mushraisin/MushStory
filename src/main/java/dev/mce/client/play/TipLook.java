package dev.mce.client.play;

import dev.mce.client.ui.Game;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

/** What a thing is, in the windows of the game part, has the colours of their style and not the violet of the game. */
final class TipLook {
    private TipLook() {}

    /** @param bag the inventory of the story lies over the windows of the game */
    static void color(RenderTooltipEvent.Color e, boolean bag) {
        Screen s = Minecraft.getInstance().screen;
        if (s == null || !bag && !s.getClass().getPackageName().startsWith("dev.mce.client.play")) return;
        int[] c = Game.tip();
        e.setBackgroundStart(c[0]);
        e.setBackgroundEnd(c[1]);
        e.setBorderStart(c[2]);
        e.setBorderEnd(c[3]);
    }
}
