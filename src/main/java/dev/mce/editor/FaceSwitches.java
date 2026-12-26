package dev.mce.editor;

import dev.mce.client.ui.Ui;
import dev.mce.editor.FaceEdit.Part;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** Below the figure of a character: whether the eyes and the mouth move, each for itself (D156). */
final class FaceSwitches {
    static final int HEIGHT = 16;
    private static final String[] NAMES = {"eyes", "mouth"};
    private static final Part[][] PARTS = {{Part.EYES, Part.BROWS}, {Part.MOUTH}};

    private final FaceEdit edit;
    private int x, y, half;

    FaceSwitches(DocTree tree) {
        edit = new FaceEdit(tree);
    }

    void layout(int x, int y, int width) {
        this.x = x;
        this.y = y;
        half = width / 2;
    }

    private boolean on(int i) {
        for (Part p : PARTS[i]) if (edit.on(p)) return true;
        return false;
    }

    void render(GuiGraphics g, Font font, int mx, int my) {
        for (int i = 0; i < NAMES.length; i++) {
            int left = x + i * half;
            boolean over = at(mx, my) == i;
            FormPaint.toggle(g, left + 2, y + 3, on(i));
            g.drawString(font, I18n.get("mce.editor.look." + NAMES[i]), left + 25, y + 4, over ? Ui.gold() : Ui.text());
        }
    }

    private int at(double mx, double my) {
        return my < y || my >= y + HEIGHT || mx < x || mx >= x + 2 * half ? -1 : (int) ((mx - x) / half);
    }

    boolean click(double mx, double my) {
        int i = at(mx, my);
        if (i < 0) return false;
        edit.turn(!on(i), PARTS[i]);
        return true;
    }
}
