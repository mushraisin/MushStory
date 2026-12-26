package dev.mce.editor;

import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Little figures to choose from, each of them alive (D145, D146). */
final class MoveGrid {
    private static final int GAP = 5, LEAST = 76, TALL = 96, NAME = 22;

    /** Draws one of them in its frame. */
    interface Body {
        void draw(GuiGraphics g, String id, int x0, int y0, int x1, int y1, boolean on);
    }

    private final Body body;
    List<Suggest.Option> shown = List.of();
    private String picked = "";
    private int left, top, right, bottom;
    private double scroll, wanted;

    MoveGrid(Body body) {
        this.body = body;
    }

    void layout(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    private int columns() {
        return Math.max(1, ((right - left) + GAP) / (LEAST + GAP));
    }

    /** They fill the row. */
    private int tile() {
        return ((right - left) + GAP) / columns() - GAP;
    }

    // --- where it is ---

    private double most() {
        int rows = (shown.size() + columns() - 1) / columns();
        return Math.max(0, rows * (TALL + GAP) - GAP - (bottom - top));
    }

    /** What is looked for is picked at once, so that Enter takes it. */
    String found(String looked, String picked) {
        boolean there = shown.stream().anyMatch(o -> o.value().equals(picked));
        return looked.isEmpty() || there || shown.isEmpty() ? picked : shown.get(0).value();
    }

    /** Not further than there is something. */
    void cut() {
        wanted = Math.min(wanted, most());
        scroll = Math.min(scroll, most());
    }

    void top() {
        scroll = wanted = 0;
    }

    /** So that one of them is seen. */
    void to(String id) {
        for (int i = 0; i < shown.size(); i++)
            if (shown.get(i).value().equals(id))
                scroll = wanted = Math.clamp((i / columns() - 1) * (TALL + GAP), 0, most());
    }

    void scroll(double by) {
        wanted = Math.clamp(wanted - by * (TALL + GAP) / 2, 0, most());
    }

    int at(double mx, double my) {
        if (my < top || my >= bottom || mx < left) return -1;
        int tile = tile(), c = (int) ((mx - left) / (tile + GAP)), r = (int) ((my - top + scroll) / (TALL + GAP));
        if (c >= columns() || mx - left - c * (tile + GAP) > tile) return -1;
        if (my - top + scroll - r * (TALL + GAP) > TALL) return -1;
        int i = r * columns() + c;
        return i < shown.size() ? i : -1;
    }

    // --- picture ---

    void render(GuiGraphics g, Font font, int over, String picked) {
        this.picked = picked;
        scroll += (wanted - scroll) * 0.4;
        g.enableScissor(left, top, right + 6, bottom);
        g.drawManaged(() -> seen(i -> frame(g, i, over)));
        seen(i -> body(g, i, over));
        g.pose().pushPose();
        g.pose().translate(0, 0, 120);
        g.drawManaged(() -> seen(i -> name(g, font, i, over)));
        g.pose().popPose();
        g.disableScissor();
        if (most() > 0) bar(g);
    }

    private void bar(GuiGraphics g) {
        int tall = bottom - top, h = (int) Math.max(16, tall * tall / (tall + most()));
        int y = top + (int) ((tall - h) * scroll / most());
        g.fill(right + 5, y, right + 7, y + h, Ui.soft());
    }

    private void seen(IntConsumer each) {
        for (int i = 0; i < shown.size(); i++) if (y(i) + TALL > top && y(i) < bottom) each.accept(i);
    }

    private int x(int i) {
        return left + i % columns() * (tile() + GAP);
    }

    private int y(int i) {
        return top + i / columns() * (TALL + GAP) - (int) Math.round(scroll);
    }

    private boolean on(int i) {
        return shown.get(i).value().equals(picked);
    }

    private void frame(GuiGraphics g, int i, int over) {
        int x = x(i), y = y(i);
        Ui.panel(g, x, y, x + tile(), y + TALL);
        if (on(i) || i == over) Ui.frame(g, x, y, x + tile(), y + TALL, on(i) ? Ui.gold() : Ui.soft());
    }

    private void body(GuiGraphics g, int i, int over) {
        int x = x(i), y = y(i);
        if (y + TALL - NAME <= top + 8 || y >= bottom - 8) return;
        body.draw(g, shown.get(i).value(), x + 1, y + 2, x + tile() - 1, y + TALL - NAME, i == over || on(i));
    }

    private void name(GuiGraphics g, Font font, int i, int over) {
        var rows = Ui.rows(font, words(shown.get(i)), tile() - 6);
        int row = y(i) + TALL - (rows.size() == 1 ? 15 : 20), ink = on(i) ? Ui.gold() : i == over ? Ui.text() : Ui.soft();
        for (int k = 0; k < Math.min(2, rows.size()); k++)
            Ui.centered(g, font, rows.get(k), x(i) + tile() / 2f, row + k * 9, ink);
    }

    static String words(Suggest.Option o) {
        return o.label().isBlank() ? DocWords.plain(o.value()) : o.label();
    }
}
