package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Under the hint of a hand or a foot: what it is tied to (D47). */
final class TieList {
    private static final int ROW = 12, MOST = 9;

    private final Rig rig;
    private final Ties ties;
    private List<Ties.To> options = List.of();
    private int x, top, bottom;

    TieList(Rig rig, Ties ties) {
        this.rig = rig;
        this.ties = ties;
    }

    void layout(int width, int top, boolean open) {
        x = width - Numbers.WIDTH - 8;
        this.top = top;
        options = open && rig.part.end() != null ? ties.options(rig.part) : List.of();
        if (options.size() > MOST) options = options.subList(0, MOST);
        bottom = options.isEmpty() ? top : top + 20 + options.size() * ROW;
    }

    boolean over(double mx, double my) {
        return mx >= x && my >= top && my < bottom;
    }

    private Ties.To at(double mx, double my) {
        int row = (int) Math.floor((my - top - 17) / ROW);
        return over(mx, my) && row >= 0 && row < options.size() ? options.get(row) : null;
    }

    void click(double mx, double my) {
        Ties.To to = at(mx, my);
        if (to != null) ties.tie(rig.part, to.value());
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (options.isEmpty()) return;
        Ui.panel(g, x, top, x + Numbers.WIDTH, bottom);
        Icon.BIND.draw(g, x + 6, top + 4, Ui.gold());
        g.drawString(font, Component.translatable("mce.editor.tie"), x + 19, top + 5, Ui.gold());
        String now = ties.now(rig.part);
        Ties.To hot = at(mx, my);
        for (int i = 0; i < options.size(); i++) {
            Ties.To o = options.get(i);
            int y = top + 17 + i * ROW;
            boolean on = o.value().equals(now);
            if (on || o == hot) g.fill(x + 2, y, x + Numbers.WIDTH - 2, y + ROW, on ? Ui.picked() : Ui.HOVER);
            Ui.ring(g, x + 11, y + ROW / 2f, 2.8f, 1, 0, 360, on ? Ui.gold() : Ui.off());
            if (on) Ui.disc(g, x + 11, y + ROW / 2f, 1.6f, Ui.gold());
            g.drawString(
                    font, Ui.fit(font, o.name(), Numbers.WIDTH - 24), x + 19, y + 2, on ? Ui.text() : Ui.soft(), false);
        }
    }
}
