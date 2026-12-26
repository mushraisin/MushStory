package dev.mce.client.selftest;

import dev.mce.client.ui.Bounds;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Says with every picture which words leave their frame and what leaves the screen ({@link Bounds}). */
final class Edges {
    private GuiGraphics last;

    Edges() {
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, e -> last = e.getGuiGraphics());
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Pre.class, e -> {
            last = e.getGuiGraphics();
            ((Bounds.Drawn) last).mce$boxes().clear(); // what lies behind a window is dark and blurred
        });
    }

    /** How much was looked at: with nothing there is nothing wrong either. */
    int seen() {
        return last == null ? 0 : ((Bounds.Drawn) last).mce$boxes().size();
    }

    List<String> wrong() {
        if (last == null) return List.of();
        return Bounds.wrong(((Bounds.Drawn) last).mce$boxes(), last.guiWidth(), last.guiHeight());
    }
}
