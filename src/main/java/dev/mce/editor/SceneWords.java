package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiField;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The text of the chosen key. */
final class SceneWords extends UiField {
    private final Font font;
    private final DocTree tree;

    SceneWords(Font font, DocTree tree, int x, int y, int width) {
        super(font, x, y, width, 16);
        this.font = font;
        this.tree = tree;
        setMaxLength(2000);
    }

    /** There is something to write; the panels may be hidden. */
    boolean wanted;

    void show(JsonObject key) {
        setResponder(x -> {});
        visible = key != null && key.has("text");
        wanted = visible;
        if (!visible) return;
        String id = key.get("text").getAsString();
        String now = tree.text.getOrDefault(id, "");
        setValue(now.equals("...") ? "" : now); // nothing written yet
        boolean[] typed = {false};
        setResponder(x -> {
            if (!typed[0]) tree.history.remember(tree); // all that is typed at once goes back at once
            typed[0] = true;
            tree.text.put(id, x);
            tree.changedText.add(id);
            tree.dirty = true;
        });
    }

    /** On top of the column of panels, under its name. */
    void place(int x, int y, int width) {
        setX(x + 5);
        setY(y + 18);
        setWidth(width - 10);
    }

    int below() {
        return getY() + 18;
    }

    /** What lies under the field. */
    void back(GuiGraphics g) {
        if (!visible) return;
        Ui.panel(g, getX() - 5, getY() - 18, getX() + width + 5, below() - 3);
        g.drawString(font, Component.translatable("mce.editor.key.subtitle"), getX() + 1, getY() - 13, Ui.gold());
    }

    void hint(GuiGraphics g) {
        if (visible && getValue().isEmpty() && !isFocused())
            g.drawString(font, Component.translatable("mce.editor.hint.text"), getX() + 3, getY() + 3, Ui.off());
    }

    /** A picked line is written over at once, like a cell of a table; false when nobody waits for the letter. */
    boolean over(char c) {
        if (!visible || !active || isFocused() || c < ' ') return false;
        moveCursorToEnd(false);
        setHighlightPos(0);
        return true;
    }
}
