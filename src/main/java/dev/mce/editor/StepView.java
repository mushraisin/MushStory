package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.editor.Step.Does;
import dev.mce.editor.Step.Need;
import dev.mce.editor.StepPanel.Row;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** How {@link StepPanel} looks, and what is under the mouse there: four columns, read like a sentence. */
final class StepView {
    static final int HEIGHT = 118;
    private static final int ROW = 14, TOP = 32, ROWS = 6, WHO = 92, SIDE = 112, MARK = 19;

    private final StepPanel p;
    /** The list at the side: it shows steps now. */
    ScriptPanel script;

    private final Font font;
    private int top, width, firstWho;
    /** Where the columns of what can be done begin; the last one is where they end. */
    private final int[] does = new int[(Does.values().length + ROWS - 1) / ROWS + 1];

    StepView(StepPanel p, Font font) {
        this.p = p;
        this.font = font;
    }

    void layout(int width, int bottom) {
        this.width = width;
        top = bottom - HEIGHT;
        int x = does[0] = WHO + 6;
        for (int c = 0; c + 1 < does.length; c++) {
            int wide = 0;
            for (Does d : Does.values()) if (d.ordinal() / ROWS == c) wide = Math.max(wide, font.width(said(d)));
            does[c + 1] = x += wide + MARK + 2;
        }
        p.words.setX(right() + 2);
        p.words.setY(top + TOP - 1);
        p.wide(width - right() - 12);
        p.words.visible = p.on() && p.does == Does.SAY;
    }

    int top() {
        return top;
    }

    private static String said(Does d) {
        return I18n.get("mce.editor.step." + d.id());
    }

    private int aimLeft() {
        return does[does.length - 1] + 6;
    }

    private int right() {
        return width - SIDE;
    }

    private int rowAt(double my) {
        int r = (int) Math.floor((my - top - TOP) / ROW);
        return r >= 0 && r < ROWS ? r : -1;
    }

    boolean click(double mx, double my) {
        if (!p.on() || my < top) return p.on() && script.click(mx, my);
        p.told = "";
        int r = rowAt(my);
        if (p.words.visible && p.words.isMouseOver(mx, my)) return false; // the field itself takes it
        p.words.setFocused(false);
        if (r < 0) return true;
        if (mx < WHO) {
            List<Row> all = p.bodies();
            if (r + firstWho < all.size()) p.who(all.get(r + firstWho).value());
            else if (r + firstWho == all.size()) p.host.somebody();
        } else if (mx < aimLeft() - 6) {
            int c = 0;
            while (c + 2 < does.length && mx >= does[c + 1]) c++;
            if (r + c * ROWS < Does.values().length) p.pick(Does.values()[r + c * ROWS]);
        } else if (mx < right() - 4) {
            List<Row> all = p.aims();
            if (r + p.firstTo < all.size()) p.aim(all.get(r + p.firstTo));
        } else side(r, mx, my);
        return true;
    }

    /** Where the second button of a row begins. */
    private int middle() {
        return right() + (int) ((width - right() - 8) * 0.47);
    }

    private void side(int r, double mx, double my) {
        if (r == 0 && p.does.needs(Need.ITEM)) {
            p.box.near(mx, my);
            p.box.open(p.session.known.of("item"), o -> {
                p.item = o.value();
                p.tries();
            });
        } else if (r == 3) {
            p.camera = !p.camera;
            p.tries();
        } else if (r == 4 && p.list.picked()) {
            if (mx < middle()) p.list.next();
            else p.list.remove();
        } else if (r == 4) {
            p.together = !p.together;
            p.tries();
        } else if (r == 5) {
            if (mx < middle()) p.add();
            else p.close();
        }
    }

    boolean scroll(double mx, double my, int by) {
        if (!p.on() || my < top) return p.on() && script.scroll(mx, my, by);
        if (mx < WHO)
            firstWho = Math.clamp(firstWho + by, 0, Math.max(0, p.bodies().size() + 1 - ROWS));
        else if (mx >= aimLeft() && mx < right())
            p.firstTo = Math.clamp(p.firstTo + by, 0, Math.max(0, p.aims().size() - ROWS));
        return true;
    }

    void render(GuiGraphics g, int mx, int my) {
        Ui.panel(g, 0, top, width, top + HEIGHT + 4);
        String at = String.format(Locale.ROOT, "%.1f", p.time / 20f);
        g.drawString(font, I18n.get("mce.editor.step"), 8, top + 7, Ui.gold(), false);
        int x = 14 + font.width(I18n.get("mce.editor.step"));
        g.drawString(font, at, x, top + 7, Ui.muted(), false);
        String line = p.told.isEmpty() ? StepList.sentence(p, p.step()) : p.told;
        g.drawString(
                font,
                Ui.fit(font, line, width - does[0] - 10),
                does[0] + 3,
                top + 7,
                p.step().ready() ? Ui.text() : Ui.muted(),
                false);
        head(g, font, "who", 4);
        head(g, font, "does", does[0]);
        head(g, font, p.does.needs(Need.GESTURE) ? "gesture" : "to", aimLeft());
        List<Row> all = p.bodies();
        all.add(new Row("+", I18n.get("mce.editor.step.somebody"), Icon.PLUS));
        rows(g, font, all, firstWho, 4, WHO - 6, p.who, p.does.needs(Need.WHO), mx, my);
        for (Does d : Does.values()) {
            int c = d.ordinal() / ROWS, cy = top + TOP + d.ordinal() % ROWS * ROW;
            cell(g, font, said(d), d.icon, does[c], cy, does[c + 1] - does[c] - 2, d == p.does, true, mx, my);
        }
        String is = p.does.needs(Need.GESTURE) ? p.gesture : p.at != null ? "+place" : p.to;
        rows(g, font, p.aims(), p.firstTo, aimLeft(), right() - 6, is, true, mx, my);
        side(g, font, mx, my);
    }

    private void head(GuiGraphics g, Font font, String what, int x) {
        g.drawString(font, I18n.get("mce.editor.step.col." + what), x + 4, top + 21, Ui.muted(), false);
    }

    private void rows(
            GuiGraphics g,
            Font font,
            List<Row> all,
            int first,
            int x0,
            int x1,
            String is,
            boolean live,
            int mx,
            int my) {
        for (int i = 0; i < ROWS && i + first < all.size(); i++) {
            Row r = all.get(i + first);
            cell(
                    g,
                    font,
                    r.label(),
                    r.icon(),
                    x0,
                    top + TOP + i * ROW,
                    x1 - x0,
                    live && r.value().equals(is),
                    live,
                    mx,
                    my);
        }
        if (all.size() <= ROWS) return;
        int room = ROWS * ROW,
                bar = room * ROWS / all.size(),
                y = top + TOP + (room - bar) * first / (all.size() - ROWS);
        g.fill(x1 + 1, y, x1 + 3, y + bar, Ui.gold());
    }

    private static void cell(
            GuiGraphics g,
            Font font,
            String s,
            Icon icon,
            int x,
            int y,
            int w,
            boolean on,
            boolean live,
            int mx,
            int my) {
        boolean hot = live && mx >= x && mx < x + w && my >= y && my < y + ROW;
        if (on || hot) g.fill(x, y, x + w, y + ROW - 1, on ? Ui.picked() : Ui.HOVER);
        int color = !live ? Ui.off() : on ? Ui.gold() : hot ? Ui.text() : Ui.soft();
        icon.draw(g, x + 8, y + 6.5f, Icon.SIZE, 0, color, false);
        g.drawString(font, Ui.fit(font, s, w - 17), x + 16, y + 3, color, false);
    }

    private void side(GuiGraphics g, Font font, int mx, int my) {
        int x = right(), w = width - x - 8, y = top + TOP;
        if (p.does.needs(Need.ITEM)) {
            boolean hot = mx >= x && my >= y && my < y + ROW + 4;
            Ui.inset(g, x, y, x + w, y + 18);
            if (hot) g.fill(x + 1, y + 1, x + w - 1, y + 17, Ui.HOVER);
            var id = ResourceLocation.tryParse(p.item.isEmpty() ? "minecraft:air" : p.item);
            ItemStack stack = id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id));
            if (!stack.isEmpty()) g.renderItem(stack, x + 2, y + 1);
            else Icon.GIVE.draw(g, x + 10, y + 9, Icon.SIZE, 0, Ui.muted(), false);
            g.drawString(font, Ui.fit(font, StepList.item(p.item), w - 24), x + 21, y + 5, Ui.text(), false);
        }
        check(g, font, "camera", p.camera, x, y + 3 * ROW, w, mx, my);
        int mid = middle();
        boolean old = p.list.picked();
        if (old) {
            button(g, font, "next", x, mid - 2, y + 4 * ROW - 1, true, false, mx, my);
            button(g, font, "remove", mid, x + w, y + 4 * ROW - 1, true, false, mx, my);
        } else check(g, font, "together", p.together, x, y + 4 * ROW, w, mx, my);
        button(
                g,
                font,
                old ? "change" : "add",
                x,
                mid - 2,
                y + 5 * ROW,
                p.step().ready(),
                true,
                mx,
                my);
        button(g, font, "done", mid, x + w, y + 5 * ROW, true, false, mx, my);
    }

    private static void check(GuiGraphics g, Font font, String what, boolean on, int x, int y, int w, int mx, int my) {
        boolean hot = mx >= x && mx < x + w && my >= y && my < y + ROW;
        Ui.check(g, x + 1, y + 2, on, on ? Ui.gold() : Ui.muted(), 1);
        String s = Ui.fit(font, I18n.get("mce.editor.step." + what), w - 14);
        g.drawString(font, s, x + 13, y + 3, hot ? Ui.text() : Ui.soft(), false);
    }

    private static void button(
            GuiGraphics g, Font font, String what, int x0, int x1, int y, boolean live, boolean main, int mx, int my) {
        boolean hot = live && mx >= x0 && mx < x1 && my >= y && my < y + ROW;
        dev.mce.client.ui.UiButton.face(g, x0, y, x1, y + ROW, live, hot, false, main, hot ? 1 : 0);
        int color = !live ? Ui.off() : main ? Ui.gold() : hot ? Ui.text() : Ui.soft();
        Ui.centered(g, font, I18n.get("mce.editor.step." + what), (x0 + x1) / 2f, y + 3.5f, color);
    }
}
