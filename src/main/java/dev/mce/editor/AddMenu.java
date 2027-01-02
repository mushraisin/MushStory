package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/** The window of "Add" (D77): on the left what it is about, on the right what can happen. Typing looks in all. */
final class AddMenu {
    private static final int LIST = 258, ROW = 15, TOP = 24;

    private AddGroups all;
    private Consumer<Piece> then;
    private String group = "", query = "", title;
    private int x, y, w, h, side, first, picked;
    /** How tall a subject is: all of them are seen in a low window too. */
    private int tall = ROW;

    void open(AddGroups all, Consumer<Piece> then) {
        open(all, "mce.editor.add", then);
    }

    /** @param title a text key */
    void open(AddGroups all, String title, Consumer<Piece> then) {
        this.all = all;
        this.title = title;
        this.then = then;
        query = "";
        first = 0;
        picked = -1;
        if (!all.groups().containsKey(group))
            group = all.groups().keySet().iterator().next();
    }

    boolean visible() {
        return all != null;
    }

    void close() {
        all = null;
    }

    static String words(Piece p) {
        String s = I18n.get("mce.editor.piece." + p.label()), lead = I18n.get("mce.editor.if.lead") + " ";
        if (ConditionPieces.is(p) && s.startsWith(lead)) s = s.substring(lead.length());
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    /** Also by what it can be: rain is a weather. */
    private static String sought(Piece p) {
        String more = "mce.editor.find." + p.label();
        return I18n.exists(more) ? words(p) + " " + I18n.get(more) : words(p);
    }

    private List<Piece> shown() {
        if (query.isBlank()) return all.groups().get(group);
        String q = query.strip().toLowerCase(Locale.ROOT);
        List<Piece> out = new ArrayList<>();
        all.groups()
                .values()
                .forEach(l -> l.stream()
                        .filter(p -> sought(p).toLowerCase(Locale.ROOT).contains(q))
                        .forEach(out::add));
        out.sort(java.util.Comparator.comparingInt(p -> near(words(p).toLowerCase(Locale.ROOT), q)));
        if (!out.isEmpty()) return out;
        // in other words: every one of them somewhere, whatever its ending
        all.groups().forEach((name, l) -> {
            String about = I18n.get("mce.editor.add." + name);
            l.stream()
                    .filter(p -> like((sought(p) + " " + about).toLowerCase(Locale.ROOT), q))
                    .forEach(out::add);
        });
        return out;
    }

    /** A whole word, then how a word begins, then the middle of one: who writes "бій" does not mean "обійняти". */
    private static int near(String words, String q) {
        String w = " " + words.replaceAll("[^\\p{L}\\p{N}]+", " ") + " ";
        return w.contains(" " + q + " ") ? 0 : w.contains(" " + q) ? 1 : 2;
    }

    private static boolean like(String text, String q) {
        for (String w : q.split("\\s+"))
            if (!text.contains(w.length() > 4 ? w.substring(0, Math.max(4, w.length() - 2)) : w)) return false;
        return true;
    }

    private int rows() {
        return (h - TOP - 8) / ROW;
    }

    private void take(Piece p) {
        Consumer<Piece> to = then;
        close();
        to.accept(p);
    }

    boolean click(double mx, double my) {
        if (all == null) return false;
        if (mx < x || mx >= x + w || my < y || my >= y + h) {
            close();
            return true;
        }
        int row = (int) Math.floor((my - y - TOP) / (mx < x + side ? tall : ROW));
        if (row < 0) return true;
        if (mx < x + side) {
            List<String> names = List.copyOf(all.groups().keySet());
            if (row < names.size()) {
                group = names.get(row);
                query = "";
                first = 0;
                picked = -1;
            }
            return true;
        }
        List<Piece> shown = shown();
        if (row < rows() && row + first < shown.size()) take(shown.get(row + first));
        return true;
    }

    boolean key(int code) {
        if (all == null) return false;
        int n = shown().size();
        switch (code) {
            case GLFW.GLFW_KEY_ESCAPE -> close();
            case GLFW.GLFW_KEY_BACKSPACE -> query = query.substring(0, Math.max(0, query.length() - 1));
            case GLFW.GLFW_KEY_DOWN -> picked = Math.min(picked + 1, n - 1);
            case GLFW.GLFW_KEY_UP -> picked = Math.max(picked - 1, 0);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (n > 0) take(shown().get(Math.clamp(picked, 0, n - 1)));
            }
            default -> {}
        }
        if (picked >= 0) first = Math.clamp(first, Math.max(0, picked - rows() + 1), picked);
        return true;
    }

    boolean type(char c) {
        if (all == null) return false;
        query += c;
        first = 0;
        picked = -1;
        return true;
    }

    boolean scroll(int by) {
        if (all == null) return false;
        first = Math.clamp(first + by, 0, Math.max(0, shown().size() - rows()));
        return true;
    }

    void render(GuiGraphics g, Font font, int mx, int my) {
        if (all == null) return;
        List<String> names = List.copyOf(all.groups().keySet());
        int most = all.groups().values().stream().mapToInt(List::size).max().orElse(0);
        side = 34;
        for (String n : names) side = Math.max(side, 34 + font.width(I18n.get("mce.editor.add." + n)));
        w = side + LIST;
        h = Math.min(g.guiHeight() - 30, TOP + 10 + ROW * Math.max(names.size(), most));
        tall = Math.min(ROW, (h - TOP - 6) / names.size());
        x = Math.max(0, g.guiWidth() - w - 6); // what a lesson says stays in sight
        y = Math.max(22, (g.guiHeight() - h) / 2); // below the line at the top
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.deep(0x70));
        Ui.panel(g, x, y, x + w, y + h);
        Ui.panel(g, x, y, x + w, y + h); // twice: no text may show through
        g.drawString(font, I18n.get(title), x + 9, y + 9, Ui.gold());
        String find = query.isEmpty() ? I18n.get("mce.editor.pick") : query + "_";
        g.drawString(font, find, x + side + 10, y + 9, query.isEmpty() ? Ui.muted() : Ui.gold());
        g.fill(x + side, y + 8, x + side + 1, y + h - 8, Ui.line());
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            int at = y + TOP + i * tall;
            boolean on = n.equals(group) && query.isEmpty();
            boolean hot = mx >= x && mx < x + side && my >= at && my < at + tall;
            if (on || hot) g.fill(x + 4, at, x + side - 3, at + tall - 1, on ? Ui.picked() : Ui.HOVER);
            int color = on ? Ui.gold() : hot ? Ui.text() : Ui.soft();
            AddGroups.icon(n).draw(g, x + 15, at + (tall - 1) / 2f, Icon.SIZE, 0, color, false);
            g.drawString(font, I18n.get("mce.editor.add." + n), x + 25, at + (tall - 9) / 2, color, false);
        }
        List<Piece> shown = shown();
        if (shown.isEmpty())
            g.drawString(font, I18n.get("mce.editor.pick.none"), x + side + 10, y + TOP + 3, Ui.muted());
        for (int i = 0; i < rows() && i + first < shown.size(); i++) {
            int at = y + TOP + i * ROW;
            boolean hot = mx >= x + side && mx < x + w && my >= at && my < at + ROW || i + first == picked;
            if (hot) g.fill(x + side + 4, at, x + w - 6, at + ROW - 1, Ui.picked());
            String words = Ui.fit(font, words(shown.get(i + first)), LIST - 24);
            g.drawString(font, words, x + side + 10, at + 3, hot ? Ui.gold() : Ui.text(), false);
        }
        int over = shown.size() - rows();
        if (over > 0) {
            int room = h - TOP - 8, bar = Math.max(8, room * rows() / shown.size());
            int at = y + TOP + (room - bar) * first / over;
            g.fill(x + w - 5, at, x + w - 3, at + bar, Ui.gold());
        }
        g.pose().popPose();
    }
}
