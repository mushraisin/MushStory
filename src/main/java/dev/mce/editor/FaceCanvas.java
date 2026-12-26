package dev.mce.editor;

import dev.mce.client.anim.FaceLayer;
import dev.mce.client.dialogue.Faces;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.FaceDef;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.editor.FaceEdit.Part;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** The face of a skin, large, to draw boxes on: where its eyes, brows and mouth are (D57). */
final class FaceCanvas {
    private final FaceEdit edit;
    Part part = Part.EYES;
    boolean both = true;
    private ResourceLocation skin;
    private int x0, y0, side;
    private float[] from; // the pixel a box is drawn from
    private Box drawn;

    FaceCanvas(FaceEdit edit) {
        this.edit = edit;
    }

    static int color(Part p) {
        return new int[] {Ui.blue(), Ui.gold(), Ui.green(), Ui.red()}[p.ordinal()];
    }

    void place(int x, int y, int side) {
        this.x0 = x;
        this.y0 = y;
        this.side = side;
    }

    /** All parts as the game sees them: marked and found. */
    private FaceDef.Marks places() {
        FaceDef.Marks given = edit.face().marks();
        return skin == null ? given : FaceLayer.places(skin, given).orElse(given);
    }

    List<Box> boxes(Part p) {
        return p.of(places()).orElse(List.of());
    }

    // --- drawing with the mouse ---

    /** The size of one pixel of this skin on the 8x8 face. */
    private float step() {
        return skin == null ? 1 : 1f / FaceLayer.fine(skin);
    }

    private float at(double mouse, int start) {
        float v = (float) (mouse - start) * 8 / side, step = step();
        return Math.max(0, Math.min(8 - step, (float) Math.floor(v / step) * step));
    }

    boolean over(double mx, double my) {
        return mx >= x0 && my >= y0 && mx < x0 + side && my < y0 + side;
    }

    boolean press(double mx, double my, int button) {
        if (!over(mx, my)) return false;
        if (button == 1) {
            float px = (float) (mx - x0) * 8 / side, py = (float) (my - y0) * 8 / side;
            List<Box> now = boxes(part),
                    left = now.stream().filter(b -> !b.has(px, py)).toList();
            if (left.size() < now.size()) edit.mark(part, left);
            return true;
        }
        from = new float[] {at(mx, x0), at(my, y0)};
        drag(mx, my);
        return true;
    }

    boolean drag(double mx, double my) {
        if (from == null) return false;
        float x = at(mx, x0), y = at(my, y0), step = step();
        float left = Math.min(x, from[0]), top = Math.min(y, from[1]);
        drawn = new Box(left, top, Math.abs(x - from[0]) + step, Math.abs(y - from[1]) + step);
        return true;
    }

    boolean release() {
        if (from == null) return false;
        edit.mark(part, FaceEdit.placed(part, boxes(part), drawn, both));
        from = null;
        drawn = null;
        return true;
    }

    // --- the picture ---

    void render(GuiGraphics g, ResourceLocation skin, int mx, int my) {
        this.skin = skin;
        Ui.inset(g, x0 - 1, y0 - 1, x0 + side + 1, y0 + side + 1);
        Faces.draw(g, skin, x0, y0, side, 1);
        int fine = FaceLayer.fine(skin), lines = 8 * Math.min(fine, 4);
        for (int i = 1; i < lines; i++) {
            int at = side * i / lines, color = i * 8 % lines == 0 ? 0x40000000 : 0x1C000000;
            g.fill(x0 + at, y0, x0 + at + 1, y0 + side, color);
            g.fill(x0, y0 + at, x0 + side, y0 + at + 1, color);
        }
        for (Part p : Part.values()) if (p != part) boxes(p).forEach(b -> frame(g, b, Ui.fade(color(p), 0.45f), 1));
        List<Box> mine = drawn == null ? boxes(part) : FaceEdit.placed(part, boxes(part), drawn, both);
        for (Box b : mine) {
            frame(g, b, 0xC0000000, 3);
            frame(g, b, color(part), 2);
        }
        if (from == null && over(mx, my)) {
            float step = step();
            frame(g, new Box(at(mx, x0), at(my, y0), step, step), 0xC0FFFFFF, 1);
        }
    }

    private void frame(GuiGraphics g, Box b, int color, int thick) {
        int l = x0 + Math.round(b.x() * side / 8), t = y0 + Math.round(b.y() * side / 8);
        int r = x0 + Math.round(b.right() * side / 8), d = y0 + Math.round(b.bottom() * side / 8);
        g.fill(l, t, r, t + thick, color);
        g.fill(l, d - thick, r, d, color);
        g.fill(l, t + thick, l + thick, d - thick, color);
        g.fill(r - thick, t + thick, r, d - thick, color);
    }
}
