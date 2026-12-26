package dev.mce.editor;

import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.StarChart;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.Stars;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The constellation of a character: one of the ready ones, or drawn star by star with the mouse (D104). */
final class SignScreen extends Screen {
    private static final int TOP = 28, COLUMNS = 3, SMALL = 2, BOX = (Stars.GRID - 1) * SMALL + 20;

    private final Screen back;
    private final Consumer<String> take;
    private final List<Stars.Star> stars = new ArrayList<>();
    private final List<Stars.Line> lines = new ArrayList<>();
    /** The name of a ready one that was not changed, or nothing. */
    private String name = "";

    private int pen = -1, held = -1;
    private boolean moved;

    private SignScreen(Screen back, String now, Consumer<String> take) {
        super(Component.translatable("mce.editor.sign.title"));
        this.back = back;
        this.take = take;
        show(Stars.parse(now) == null ? Stars.NAMES.get(0) : now);
    }

    /** From a field of a document. */
    static void ask(String now, Consumer<String> take) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new SignScreen(mc.screen, now, take));
    }

    private void show(String what) {
        Stars s = Stars.parse(what);
        stars.clear();
        lines.clear();
        stars.addAll(s.stars());
        lines.addAll(s.lines());
        name = Stars.NAMES.contains(what) ? what : "";
        pen = -1;
    }

    @Override
    protected void init() {
        int x = width - 98, y = height - 24;
        button("gui.back", x, y, Icon.BACK, this::onClose);
        button("gui.done", x - 94, y, Icon.CHECK, this::finish);
        button("mce.editor.sign.clear", x - 188, y, Icon.TRASH, () -> {
            stars.clear();
            lines.clear();
            name = "";
            pen = -1;
        });
    }

    private void button(String text, int x, int y, Icon icon, Runnable does) {
        addRenderableWidget(new UiButton(Component.translatable(text), x, y, 90, 18, does).icon(icon));
    }

    private void finish() {
        if (stars.isEmpty()) return;
        take.accept(name.isEmpty() ? new Stars(stars, lines).written() : name);
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- places ---

    private int step() {
        return Math.max(6, Math.min((height - TOP - 66) / (Stars.GRID - 1), (width - 40 - shelf()) / (Stars.GRID - 1)));
    }

    private int shelf() {
        return COLUMNS * (BOX + 4);
    }

    private int left() {
        int room = width - shelf() - 24;
        return 12 + Math.max(0, (room - step() * (Stars.GRID - 1)) / 2);
    }

    private static final int UP = TOP + 12;

    private int near(double mx, double my) {
        for (int i = 0; i < stars.size(); i++) {
            Stars.Star s = stars.get(i);
            if (Math.hypot(left() + s.x() * step() - mx, UP + s.y() * step() - my) < Math.max(6, step() * 0.6))
                return i;
        }
        return -1;
    }

    /** The place of the grid under the mouse, or null. */
    private Stars.Star place(double mx, double my) {
        double x = (mx - left()) / step(), y = (my - UP) / step();
        if (x < -0.6 || y < -0.6 || x > Stars.GRID - 0.4 || y > Stars.GRID - 0.4) return null;
        return new Stars.Star(
                Mth.clamp((int) Math.round(x), 0, Stars.GRID - 1), Mth.clamp((int) Math.round(y), 0, Stars.GRID - 1));
    }

    private int ready(double mx, double my) {
        int x = (int) Math.floor((mx - (width - shelf() - 8)) / (BOX + 4)),
                y = (int) Math.floor((my - TOP) / (BOX + 4));
        int i = y * COLUMNS + x;
        return x < 0 || x >= COLUMNS || y < 0 || i >= Stars.NAMES.size() ? -1 : i;
    }

    // --- the mouse ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int ready = ready(mx, my);
        if (ready >= 0) {
            show(Stars.NAMES.get(ready));
            return true;
        }
        Stars.Star at = place(mx, my);
        if (at == null) return false;
        int i = near(mx, my);
        if (button == 1) {
            if (i < 0) pen = -1;
            else remove(i);
            return true;
        }
        moved = false;
        if (i < 0) {
            if (stars.size() >= Stars.MOST || stars.contains(at)) return true;
            stars.add(at);
            i = stars.size() - 1;
            if (pen >= 0) lines.add(new Stars.Line(pen, i));
            pen = i;
            moved = true; // it was put, not picked
            name = "";
        }
        held = i;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        Stars.Star at = place(mx, my);
        if (held < 0 || at == null || stars.contains(at)) return held >= 0;
        stars.set(held, at);
        name = "";
        moved = true;
        return true;
    }

    /** A star that was only pressed is joined with the one before, or let go of it. */
    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        int i = held;
        held = -1;
        if (i < 0 || moved) return super.mouseReleased(mx, my, button);
        if (pen >= 0 && pen != i) {
            int from = pen;
            if (!lines.removeIf(l -> l.a() == from && l.b() == i || l.a() == i && l.b() == from))
                lines.add(new Stars.Line(from, i));
            name = "";
        }
        pen = pen == i ? -1 : i;
        return true;
    }

    private void remove(int i) {
        stars.remove(i);
        lines.removeIf(l -> l.a() == i || l.b() == i);
        lines.replaceAll(l -> new Stars.Line(l.a() > i ? l.a() - 1 : l.a(), l.b() > i ? l.b() - 1 : l.b()));
        pen = -1;
        name = "";
    }

    // --- the picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, title.getString(), 10, 9);
        int step = step(), x = left(), y = UP, size = step * (Stars.GRID - 1);
        Ui.inset(g, x - 10, y - 10, x + size + 11, y + size + 11);
        g.drawManaged(() -> {
            for (int i = 0; i < Stars.GRID; i++)
                for (int k = 0; k < Stars.GRID; k++)
                    g.fill(x + i * step, y + k * step, x + i * step + 1, y + k * step + 1, 0x30FFFFFF);
        });
        Stars now = new Stars(stars, lines);
        StarChart.draw(g, now, x, y, step, stars.size(), stars.size(), 0, 1);
        for (int i = 0; i < stars.size(); i++) {
            int sx = x + stars.get(i).x() * step, sy = y + stars.get(i).y() * step;
            g.drawString(font, String.valueOf(i + 1), sx + 4, sy - 9, i == pen ? Ui.gold() : Ui.muted());
        }
        int over = near(mx, my);
        if (pen >= 0) mark(g, x, y, pen, Ui.gold());
        if (over >= 0 && over != pen) mark(g, x, y, over, Ui.text());
        Stars.Star at = over < 0 && ready(mx, my) < 0 ? place(mx, my) : null;
        if (at != null && stars.size() < Stars.MOST)
            g.fill(
                    x + at.x() * step - 1,
                    y + at.y() * step - 1,
                    x + at.x() * step + 2,
                    y + at.y() * step + 2,
                    0x90FFFFFF);
        int row = y + size + 16;
        for (var words : Ui.rows(font, I18n.get("mce.editor.sign.how"), width - shelf() - 30)) {
            g.drawString(font, words, 12, row, Ui.muted());
            row += 10;
        }
        shelf(g, ready(mx, my));
        for (var r : renderables) r.render(g, mx, my, partial);
    }

    private void mark(GuiGraphics g, int x, int y, int i, int color) {
        int sx = x + stars.get(i).x() * step(), sy = y + stars.get(i).y() * step();
        Ui.frame(g, sx - 4, sy - 4, sx + 5, sy + 5, color);
    }

    private void shelf(GuiGraphics g, int over) {
        for (int i = 0; i < Stars.NAMES.size(); i++) {
            String id = Stars.NAMES.get(i);
            int x = width - shelf() - 8 + i % COLUMNS * (BOX + 4), y = TOP + i / COLUMNS * (BOX + 4);
            Stars s = Stars.parse(id);
            Ui.panel(g, x, y, x + BOX, y + BOX);
            boolean on = id.equals(name);
            if (on || i == over) Ui.frame(g, x, y, x + BOX, y + BOX, on ? Ui.gold() : Ui.soft());
            StarChart.draw(
                    g, s, x + 10, y + 10, SMALL, s.stars().size(), s.stars().size(), 0, on || i == over ? 1 : 0.75f);
        }
        if (over >= 0 || !name.isEmpty()) {
            int y = TOP + Mth.positiveCeilDiv(Stars.NAMES.size(), COLUMNS) * (BOX + 4) + 3;
            String id = over >= 0 ? Stars.NAMES.get(over) : name;
            Ui.centered(g, font, I18n.get("mce.editor.value.sign." + id), width - 8 - shelf() / 2f - 2, y, Ui.soft());
        }
    }
}
