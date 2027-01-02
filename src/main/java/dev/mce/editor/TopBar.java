package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The line at the top of every editor (D230), the same everywhere as in the editor of cutscenes: back and the name on the left;
 * undo, redo, what comes next, try it and save on the right.
 */
final class TopBar {
    static final int TALL = 19;
    private static final int HIGH = 15, GAP = 2;

    /** A window with this line; help stands in it as a key only. */
    interface On {}

    private final Font font = Minecraft.getInstance().font;
    private final int left, right;
    private final Consumer<UiButton> to;
    private int nameTill, x;
    /** To change its words. */
    UiButton test;

    private UiButton undo, redo;

    TopBar(Screen s, int left, Consumer<UiButton> to) {
        this.left = left;
        this.to = to;
        right = s.width;
        x = right - Help.room(font, s) - 18;
        nameTill = x;
    }

    TopBar back(Runnable does) {
        place(new UiButton(Component.translatable("gui.back"), left + 3, 2, 18, HIGH, does).icon(Icon.BACK), "gui.back");
        return this;
    }

    /** From the right to the left. */
    UiButton add(String key, Icon icon, Runnable does) {
        int w = font.width(Component.translatable(key)) + Icon.SIZE + 11;
        x -= w + GAP;
        UiButton b = new UiButton(Component.translatable(key), x, 2, w, HIGH, does).icon(icon);
        place(b, null);
        return b;
    }

    /** Only a picture; what it does is told under the mouse. */
    UiButton small(String key, Icon icon, Runnable does) {
        x -= 18 + GAP;
        UiButton b = new UiButton(Component.translatable(key), x, 2, 18, HIGH, does).icon(icon);
        place(b, key);
        return b;
    }

    private void place(UiButton b, String tip) {
        if (tip != null) b.setTooltip(Tooltip.create(Component.translatable(tip)));
        nameTill = Math.min(nameTill, b.getX() > left + 30 ? b.getX() - 6 : nameTill);
        to.accept(b);
    }

    /** What all documents have. @param next null when nothing can follow */
    TopBar usual(Runnable save, Runnable tries, Runnable next, DocTree tree, Runnable changed) {
        return usual(save, "mce.editor.test", tries, next, tree, changed);
    }

    /** @param test what trying it is called here */
    TopBar usual(Runnable save, String test, Runnable tries, Runnable next, DocTree tree, Runnable changed) {
        add("mce.editor.save", Icon.SAVE, save).primary();
        this.test = add(test, Icon.START, tries);
        if (next != null) add("mce.editor.next", Icon.REACH, next);
        x -= 6;
        redo = small("mce.editor.cut.redo", Icon.REDO, () -> {
            tree.history.redo(tree);
            changed.run();
        });
        undo = small("mce.editor.cut.undo", Icon.UNDO, () -> {
            tree.history.undo(tree);
            changed.run();
        });
        return this;
    }

    /** Behind the buttons. */
    void render(GuiGraphics g, Icon icon, String name, boolean changed) {
        g.fillGradient(left, 0, right, TALL, 0xFF1C2132, 0xFF141825);
        g.fill(left, TALL - 1, right, TALL, 0xFF0B0D14);
        int at = left + 26;
        if (icon != null) {
            icon.draw(g, at, 4, Ui.gold());
            at += 13;
        }
        g.drawString(font, Ui.fit(font, name + (changed ? " *" : ""), nameTill - at), at, 5, changed ? Ui.gold() : Ui.text(), false);
    }
}
