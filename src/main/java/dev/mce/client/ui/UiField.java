package dev.mce.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** A text field in the look of MCE. The size is the outer one, the text sits inside with a margin. */
public class UiField extends EditBox {
    private static final int PAD = 4;

    public UiField(Font font, int x, int y, int width, int height) {
        super(font, x + PAD, y + (height - 8) / 2, width - 2 * PAD, 10, Component.empty());
        setBordered(false);
        setTextColor(Ui.text());
    }

    @Override
    protected boolean clicked(double mx, double my) {
        return active && visible && over(mx, my);
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        return clicked(mx, my);
    }

    private boolean over(double mx, double my) {
        return mx >= getX() - PAD && mx < getX() + width + PAD && my >= getY() - 4 && my < getY() + 12;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int x0 = getX() - PAD, y0 = getY() - 4, x1 = getX() + width + PAD, y1 = getY() + 12;
        if (visible) {
            g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, Ui.inset());
            Ui.frame(g, x0, y0, x1, y1, isFocused() ? Ui.gold() : Ui.line());
        }
        g.pose().pushPose();
        g.pose().translate(0, Projection.snap(0.5f), 0); // the letters in the middle of the box
        super.renderWidget(g, mouseX, mouseY, partial);
        g.pose().popPose();
    }
}
