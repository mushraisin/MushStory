package dev.mce.editor;

import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Words written right in their line, over as many rows as they take. */
final class WordsBox extends MultiLineEditBox {
    /** Room between the frame and the letters. */
    static final int PAD = 4;

    private static final int SIGN = 12;

    WordsBox(Font font, int x, int y, int w, int h) {
        super(font, x, y, w, h, Component.empty(), Component.empty());
        setCharacterLimit(2000);
    }

    /** The box as wide as it is now shown: vanilla breaks the lines by the width it was made with. */
    static WordsBox wide(WordsBox before, int w, int h, Runnable typed) {
        if (before != null && before.getWidth() == w) return before;
        WordsBox made = new WordsBox(Minecraft.getInstance().font, 0, 0, w, h);
        if (before != null) {
            made.setValue(before.getValue());
            made.setFocused(before.isFocused());
        }
        made.setValueListener(x -> typed.run());
        return made;
    }

    /** It grows with the words: what was turned away before there was room comes back. */
    @Override
    public void setHeight(int h) {
        super.setHeight(h);
        setScrollAmount(scrollAmount());
    }

    /** What can be put in where the caret is; null: nothing is offered. */
    private Supplier<List<Suggest.Option>> slots;

    private final SuggestBox list = new SuggestBox();

    WordsBox slots(Supplier<List<Suggest.Option>> slots) {
        this.slots = slots;
        return this;
    }

    private boolean onSign(double mx, double my) {
        return slots != null && mx >= getX() + width - SIGN && mx < getX() + width && my >= getY() + height - SIGN && my < getY() + height;
    }

    private void offer() {
        list.near(getX() + width - 130, getY() + height + 4);
        list.open(slots.get(), o -> {
            whole = false;
            o.value().chars().forEach(c -> super.charTyped((char) c, 0));
        });
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        return super.isMouseOver(mx, my) || list.visible() && list.inside(mx, my);
    }

    /** The sign that offers it, and the list. */
    void over(GuiGraphics g, int mx, int my) {
        if (slots == null) return;
        Font font = Minecraft.getInstance().font;
        int x = getX() + width - SIGN + 1, y = getY() + height - SIGN + 2;
        boolean hot = onSign(mx, my);
        g.drawString(font, "{}", x, y, hot ? Ui.gold() : Ui.soft());
        if (hot && !list.visible()) g.renderTooltip(font, Component.translatable("mce.editor.slot"), mx, my);
        if (list.visible()) list.render(g, font, mx, my, getX() + width, getY() + height);
    }

    /** The words that came with something new: the first letter replaces them, any other key keeps them. */
    void whole() {
        whole = !getValue().isEmpty();
    }

    private boolean whole;

    @Override
    public boolean charTyped(char c, int mods) {
        if (list.type(c)) return true;
        if (whole) setValue("");
        whole = false;
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (list.key(key)) return true;
        boolean out = whole && (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE);
        if (key < GLFW.GLFW_KEY_LEFT_SHIFT) whole = false; // not for Shift and the like alone
        if (out) setValue("");
        return out || super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!visible) return false; // vanilla lets a hidden field take the click
        if (list.visible()) return list.click(mx, my) || super.mouseClicked(mx, my, button);
        if (onSign(mx, my)) {
            offer();
            return true;
        }
        whole = false;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected int innerPadding() {
        return PAD;
    }

    @Override
    protected void renderDecorations(GuiGraphics g) {
        // no counter of letters
    }

    @Override
    protected void renderBackground(GuiGraphics g) {
        g.fill(getX(), getY(), getX() + width, getY() + height, Ui.inset());
        Ui.frame(g, getX(), getY(), getX() + width, getY() + height, Ui.gold());
        if (whole) g.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, Ui.picked());
    }
}
