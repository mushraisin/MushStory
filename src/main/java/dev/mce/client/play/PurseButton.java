package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.runtime.play.Fragments;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The purse beside the bag (D168): how many fragments there are; a click throws some down for somebody else. */
final class PurseButton extends AbstractButton {
    PurseButton(int middle, int y) {
        super(middle, y, 0, PurseView.HIGH, Component.translatable("mce.purse"));
        setWidth(PurseView.wide(Minecraft.getInstance().font, many()));
        setX(middle - getWidth() / 2);
        setTooltip(Tooltip.create(Component.translatable("mce.purse.throw")));
    }

    private static int many() {
        return Fragments.in(Minecraft.getInstance().player);
    }

    @Override
    public void onPress() {
        if (many() == 0) return;
        JsonObject o = new JsonObject();
        o.addProperty("throw", Screen.hasShiftDown() ? 10 : 1);
        PlayView.send("purse", o);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        PurseView.plate(g, Minecraft.getInstance().font, getX(), getY(), getWidth(), many(), isHoveredOrFocused() ? 1 : 0.85f);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput to) {
        defaultButtonNarrationText(to);
    }
}
