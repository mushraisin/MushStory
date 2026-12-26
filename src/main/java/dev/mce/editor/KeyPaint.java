package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.Locale;
import java.util.function.IntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** Draws the lines of the key panel. */
final class KeyPaint {
    private KeyPaint() {}

    /** {@code typing} is the number of the value that is typed (-1 for the only one), else -2. */
    static void line(
            GuiGraphics g,
            Font font,
            KeyLine l,
            String name,
            IntFunction<String> text,
            int typing,
            int left,
            int y,
            boolean hot,
            JsonObject lamp) {
        int right = left + KeyPanel.WIDTH - 4, x = right - KeyPanel.VALUE, in = l.depth() * 6;
        if (hot) g.fill(left + 2, y, right + 2, y + KeyPanel.ROW - 1, Ui.HOVER);
        if (l.name().equals(KeyLines.MORE)) {
            Icon.PLUS.draw(g, left + 6 + in, y + 2, Ui.green());
            g.drawString(
                    font, I18n.get("mce.editor.key.more"), left + 19 + in, y + 3, hot ? Ui.text() : Ui.soft(), false);
            return;
        }
        if (l.name().startsWith("#")) {
            heading(g, font, l, left, right, y, hot);
            return;
        }
        int room = KeyPanel.WIDTH - KeyPanel.VALUE - 12 - in;
        g.drawString(font, Ui.fit(font, name, room), left + 6 + in, y + 3, Ui.text(), false);
        if (l.flag()) {
            FormPaint.toggle(
                    g, x + 2, y + 2, (l.there() || l.of() == lamp) && l.value().getAsBoolean());
        } else if (l.value().isJsonArray()) {
            int n = l.value().getAsJsonArray().size(), w = (KeyPanel.VALUE - 12) / n;
            for (int i = 0; i < n; i++) FormPaint.value(g, font, x + i * w, y, w - 1, text.apply(i), typing == i);
        } else {
            FormPaint.value(g, font, x, y, KeyPanel.VALUE - 13, text.apply(-1), typing > -2);
        }
        if (l.there() && l.extra()) Icon.CROSS.draw(g, right - 9, y + 2, hot ? Ui.red() : Ui.off());
    }

    /** What the owner of a line is: an action, or a part of one. */
    private static String kind(KeyLine l) {
        if (l.of().has("type")) return "action:" + l.of().get("type").getAsString();
        String path = l.path(), list = path.substring(path.lastIndexOf('.') + 1).replaceAll("\\[.*", "");
        var items = ActionPieces.ITEMS.get(list);
        return items == null ? "" : items.get(0).name();
    }

    static String text(KeyLine l, int axis, boolean seconds) {
        if (l.name().equals(KeyLines.VIEW)) return CameraView.name(l.value().getAsString());
        if (!l.number()) return EditorText.value(l.name(), l.value().getAsString());
        double v = l.number(axis);
        if (seconds)
            return String.format(Locale.ROOT, "%.2f", v / 20).replaceAll("0$", "") + " "
                    + I18n.get("mce.editor.key.seconds");
        return String.format(Locale.ROOT, "%.2f", v).replaceAll("\\.?0+$", "");
    }

    private static void heading(GuiGraphics g, Font font, KeyLine l, int left, int right, int y, boolean hot) {
        int x = left + 6 + l.depth() * 6;
        switch (l.name()) {
            case KeyLines.HEAD -> {
                String list = l.value().getAsString();
                var items = ActionPieces.ITEMS.get(list);
                String type =
                        items != null ? items.get(0).name() : l.of().get("type").getAsString();
                String words = FormWords.piece("action:" + type, l.of(), 0);
                g.drawString(font, Ui.fit(font, words, right - x - 14), x, y + 3, Ui.blue(), false);
                Icon.CROSS.draw(g, right - 9, y + 2, hot ? Ui.red() : Ui.off());
            }
            case KeyLines.WAY -> {
                int n = l.of().getAsJsonArray(l.value().getAsString()).size();
                Icon.LEAD.draw(g, x, y + 2, Ui.gold());
                String words = I18n.get("mce.editor.way.points", n);
                g.drawString(
                        font, Ui.fit(font, words, right - x - 15), x + 13, y + 3, hot ? Ui.gold() : Ui.text(), false);
            }
            case KeyLines.OWN -> {
                Icon.PENCIL.draw(g, x + 6, y + 2, hot ? Ui.gold() : Ui.soft());
                String words = I18n.get("mce.editor.own.change");
                g.drawString(font, words, x + 19, y + 3, hot ? Ui.gold() : Ui.soft(), false);
            }
            case KeyLines.BLOCK -> {
                Icon.BIND.draw(g, x + 6, y + 2, hot ? Ui.gold() : Ui.soft());
                g.drawString(font, I18n.get("mce.editor.lean"), x + 19, y + 3, hot ? Ui.gold() : Ui.soft(), false);
            }
            case KeyLines.LIST -> {
                String words = FormWords.field(kind(l), l.value().getAsString());
                g.drawString(font, words, x, y + 3, Ui.gold(), false);
            }
            case KeyLines.ADD -> {
                Icon.PLUS.draw(g, x, y + 2, Ui.green());
                g.drawString(
                        font,
                        FormWords.add(l.value().getAsString()),
                        x + 13,
                        y + 3,
                        hot ? Ui.text() : Ui.soft(),
                        false);
            }
            default -> {
                Icon.PENCIL.draw(g, x, y + 2, hot ? Ui.gold() : Ui.off());
                g.drawString(
                        font, I18n.get("mce.editor.time.edit_key"), x + 13, y + 3, hot ? Ui.text() : Ui.muted(), false);
            }
        }
    }

    /**
     * The title of a panel with its marks: copy, take away, fold.
     *
     * @param both whether there is a key to copy and to take away
     * @param on the mark under the mouse, counted from the right, or -1
     */
    static void head(GuiGraphics g, Font font, String title, int left, int top, int wide, boolean both, boolean folded, int on) {
        g.drawString(font, Ui.fit(font, title, wide - (both ? 52 : 24)), left + 6, top + 5, Ui.gold());
        if (both) Icon.TRASH.draw(g, left + wide - 27, top + 4, on == 1 ? 0xFFFFFFFF : Ui.red());
        if (both) Icon.COPY.draw(g, left + wide - 41, top + 4, on == 2 ? 0xFFFFFFFF : Ui.soft());
        (folded ? Icon.CLOSED : Icon.OPEN).draw(g, left + wide - 15, top + 4, on == 0 ? Ui.gold() : Ui.soft());
    }
}
