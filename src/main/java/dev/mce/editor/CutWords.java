package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** The words of the picked line of a scene, in the column beside the picture: several rows, so a long line is seen whole. */
final class CutWords {
    private static final int HEAD = 17, TALL = 4 * 9 + 2 * WordsBox.PAD;

    private final Font font = Minecraft.getInstance().font;
    private final DocTree tree;
    final WordsBox box = new WordsBox(font, 0, 0, KeyPanel.WIDTH - 10, TALL);
    /** There is something to write; the panels may be hidden. */
    boolean wanted;

    CutWords(DocTree tree) {
        this.tree = tree;
        box.visible = false;
    }

    void show(JsonObject key) {
        box.setValueListener(x -> {});
        wanted = key != null && key.has("text");
        box.visible = wanted;
        if (!wanted) return;
        String id = key.get("text").getAsString(), now = tree.text.getOrDefault(id, "");
        box.setValue(now.equals("...") ? "" : now); // nothing written yet
        boolean[] typed = {false};
        box.setValueListener(x -> {
            if (!typed[0]) tree.history.remember(tree); // all that is typed at once goes back at once
            typed[0] = true;
            tree.text.put(id, x.replace("\n", " "));
            tree.changedText.add(id);
            tree.dirty = true;
        });
    }

    /** The words are typed now, and keys mean letters. */
    boolean typed() {
        return box.visible && box.isFocused();
    }

    void place(int x, int y) {
        box.setX(x + 5);
        box.setY(y + HEAD);
    }

    int below() {
        return box.getY() + TALL + 8;
    }

    /** What lies under the field. */
    void back(GuiGraphics g) {
        if (!box.visible) return;
        Ui.panel(g, box.getX() - 5, box.getY() - HEAD, box.getX() + box.getWidth() + 5, below() - 3);
        g.drawString(font, I18n.get("mce.editor.key.subtitle"), box.getX() + 1, box.getY() - 12, Ui.gold());
    }

    void hint(GuiGraphics g) {
        if (!box.visible || !box.getValue().isEmpty() || box.isFocused()) return;
        int y = box.getY() + WordsBox.PAD;
        for (var line : font.split(net.minecraft.network.chat.Component.translatable("mce.editor.hint.text"), box.getWidth() - 10)) {
            g.drawString(font, line, box.getX() + WordsBox.PAD, y, Ui.off(), false);
            y += 9;
        }
    }
}
