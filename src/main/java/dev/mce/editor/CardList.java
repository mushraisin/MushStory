package dev.mce.editor;

import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiCard;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;

/** Cards under heads in as many columns as there is room for; it scrolls (D77). */
final class CardList {
    static final int SMALL = 20, BIG = 54;
    private static final int GAP = 5;

    private record Head(int y, String words) {}

    final List<UiCard> cards = new ArrayList<>();
    private final List<UiCard> row = new ArrayList<>();
    private final List<Head> heads = new ArrayList<>();
    private int left, top, right, bottom, columns, tall;
    int wide;
    private double scroll;

    /** Where it stands; what was in it is gone. */
    void begin(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        int room = right - left - 14;
        columns = Math.max(1, room / 150);
        wide = (room - (columns - 1) * GAP) / columns;
        cards.clear();
        row.clear();
        heads.clear();
        tall = 0;
    }

    void add(UiCard card) {
        row.add(card);
    }

    /** What was added since the last time stands under this head. */
    void head(String words) {
        if (row.isEmpty()) return;
        heads.add(new Head(tall, words));
        tall += 13;
        int high = row.get(0).getHeight();
        for (int i = 0; i < row.size(); i++) {
            UiCard c = row.get(i);
            c.setX(left + i % columns * (wide + GAP));
            c.place = tall + i / columns * (high + GAP);
            cards.add(c);
        }
        tall += (row.size() + columns - 1) / columns * (high + GAP) + 6;
        row.clear();
    }

    void show(Consumer<AbstractWidget> to, String nothing) {
        if (cards.isEmpty()) heads.add(new Head(4, nothing));
        cards.forEach(to);
        scroll(0, true);
    }

    void first() {
        scroll = 0;
    }

    void scroll(double by, boolean active) {
        scroll = Math.clamp(scroll + by, 0, most());
        for (UiCard c : cards) {
            c.setY(c.place + top - (int) scroll);
            c.active = active;
            c.visible = c.getY() + c.getHeight() > top && c.getY() < bottom;
        }
    }

    private int most() {
        return Math.max(0, tall - (bottom - top - 2));
    }

    void render(GuiGraphics g, Font font, int mx, int my, float partial) {
        g.enableScissor(left - 6, top, right, bottom);
        int dy = top - (int) scroll;
        for (Head h : heads) g.drawString(font, h.words, left, h.y + dy, Ui.soft());
        boolean in = my >= top && my < bottom; // what is under the edge is not pointed at
        for (UiCard c : cards) c.render(g, in ? mx : -1, in ? my : -1, partial);
        g.disableScissor();
        if (most() == 0) return;
        int h = bottom - top - 2, bar = Math.max(10, h * h / tall);
        int y = top + (int) ((h - bar) * scroll / most());
        g.fill(right - 8, y, right - 6, y + bar, Ui.gold());
    }
}
