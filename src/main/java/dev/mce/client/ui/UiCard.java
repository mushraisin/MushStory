package dev.mce.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A big button with a picture, a name and a few lines about it. */
public final class UiCard extends Button {
    /** Where it stands in a list that scrolls. */
    public int place;

    private final Icon icon;
    private final String about;
    private float glow;
    /** Shown in place of the picture when it says more, as a bed does. */
    private ItemStack thing = ItemStack.EMPTY;

    public UiCard(Icon icon, Component name, String about, int x, int place, int w, int h, Runnable does) {
        super(x, place, w, h, name, b -> does.run(), DEFAULT_NARRATION);
        this.place = place;
        this.icon = icon;
        this.about = about;
    }

    public UiCard thing(ItemStack thing) {
        this.thing = thing;
        return this;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        boolean lit = active && isHoveredOrFocused();
        glow = Math.clamp(glow + (lit ? 0.15f : -0.1f), 0, 1);
        int x = getX(), y = getY();
        UiButton.face(g, x, y, x + width, y + height, active, lit, false, false, glow);
        Font font = Minecraft.getInstance().font;
        boolean small = about.isEmpty();
        if (!thing.isEmpty()) g.renderItem(thing, x + 5, small ? y + height / 2 - 8 : y + 4);
        else icon.draw(g, x + 13, small ? y + height / 2f : y + 13, 12, 0, lit ? Ui.gold() : Ui.soft(), false);
        String name = Ui.fit(font, getMessage().getString(), width - 28);
        g.drawString(font, name, x + 24, small ? y + height / 2 - 4 : y + 9, lit ? Ui.gold() : Ui.text(), false);
        if (small) return;
        var rows = Ui.rows(font, about, width - 14);
        int fit = Math.min((height - 24) / 10, rows.size());
        for (int i = 0; i < fit; i++) g.drawString(font, rows.get(i), x + 8, y + 23 + i * 10, Ui.muted(), false);
        boolean more = lit && font.split(Component.literal(about), width - 14).size() > fit;
        if (more && getTooltip() == null) setTooltip(Tooltip.create(Component.literal(about))); // the rest is read there
    }
}
