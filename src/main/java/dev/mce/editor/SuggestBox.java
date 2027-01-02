package dev.mce.editor;

import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The pop-up list over the edit box: filters while typing, pick with a click or arrows and Enter. */
final class SuggestBox {
    private static final int ROW = 11;
    private static final int MAX = 10;

    private List<Suggest.Option> all = List.of();
    private List<Suggest.Option> shown = List.of();
    private int picked = -1;
    private int first;
    private int x0, y0, x1, y1;

    private Consumer<Suggest.Option> then = o -> {};
    private boolean asks; // a question of its own: typing looks through the answers
    private double nearX, nearY = -1;
    private String query = "";
    private boolean free; // what is not in the list may be typed
    /** Turns what was typed into an offer to make it, or null. */
    private Function<String, Suggest.Option> make;

    /** Hears the option under the mouse or the arrows, so it can be seen before it is taken; null: as it was. */
    private Consumer<Suggest.Option> tries;

    private Suggest.Option tried;
    private long since;

    private boolean aside; // the list makes room for the picture

    /** What is too much for one list is asked for by what it is about (D178). */
    private final AddMenu menu = new AddMenu();

    /** One of the conditions {@code of}. */
    void which(List<Piece> of, Consumer<Piece> then) {
        close();
        menu.open(AddGroups.conditions(of), "mce.editor.if.which", then);
    }

    void tries(Consumer<Suggest.Option> tries) {
        this.tries = tries;
        aside = true;
    }

    /** The same for what is heard and not seen. */
    void hears(Consumer<Suggest.Option> tries) {
        this.tries = tries;
        aside = false;
    }

    /** For how many ticks something not taken yet is shown; 0: nothing is. */
    int trying() {
        return tried == null ? 0 : (int) (Util.getMillis() - since) / 50 + 1;
    }

    private void attempt(Suggest.Option o) {
        if (tries == null || o == tried) return;
        tried = o;
        since = Util.getMillis();
        tries.accept(o);
    }

    void open(List<Suggest.Option> options, Consumer<Suggest.Option> then) {
        open(options);
        this.then = then;
        asks = true;
        free = false;
        make = null;
    }

    /** Takes the option under the mouse; true when the click was for the box. A click beside closes it. */
    boolean click(double mx, double my) {
        if (menu.click(mx, my)) return true;
        Suggest.Option o = inside(mx, my) ? at(my) : null;
        boolean mine = inside(mx, my);
        close();
        if (o != null) then.accept(o);
        return mine;
    }

    /** A question opens there. */
    void near(double mx, double my) {
        nearX = mx;
        nearY = my;
    }

    void free(boolean free) {
        this.free = free;
    }

    void make(Function<String, Suggest.Option> make) {
        this.make = make;
    }

    boolean type(char c) {
        if (menu.type(c)) return true;
        if (!asks) return false;
        filter(query + c);
        return true;
    }

    /** Keys while it asks: arrows, Enter, Backspace. */
    boolean key(int code) {
        if (menu.key(code)) return true;
        if (!asks) return false;
        switch (code) {
            case GLFW.GLFW_KEY_UP -> move(-1);
            case GLFW.GLFW_KEY_DOWN -> move(1);
            case GLFW.GLFW_KEY_BACKSPACE -> filter(query.substring(0, Math.max(0, query.length() - 1)));
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                Suggest.Option o = picked() != null ? picked() : shown.isEmpty() ? null : shown.get(0);
                if (o == null && free && !query.isBlank()) o = new Suggest.Option(query.strip(), "");
                if (o == null) return true;
                close();
                then.accept(o);
            }
            case GLFW.GLFW_KEY_ESCAPE -> close();
            default -> {}
        }
        return true;
    }

    void open(List<Suggest.Option> options) {
        menu.close();
        attempt(null);
        tries = null;
        asks = false;
        all = options;
        filter("");
    }

    void close() {
        open(List.of());
    }

    boolean visible() {
        return menu.visible() || asks || !shown.isEmpty();
    }

    void filter(String typed) {
        query = typed;
        String q = typed.strip().toLowerCase(Locale.ROOT);
        shown = all.stream()
                .filter(o -> o.value().toLowerCase(Locale.ROOT).contains(q)
                        || o.label().toLowerCase(Locale.ROOT).contains(q))
                .sorted(java.util.Comparator.comparingInt(o -> q.isEmpty() ? 0 : far(o, q)))
                .toList();
        Suggest.Option offer = asks && make != null && !q.isEmpty() ? make.apply(typed) : null;
        if (offer != null && all.stream().noneMatch(o -> offer.value().endsWith(o.value())))
            shown = Stream.concat(shown.stream(), Stream.of(offer)).toList();
        picked = -1;
        first = 0;
    }

    /** What is called just so comes first, then what begins so. */
    static int far(Suggest.Option o, String q) {
        String called = o.label().toLowerCase(Locale.ROOT), id = o.value().toLowerCase(Locale.ROOT);
        id = id.substring(id.indexOf(':') + 1);
        return called.equals(q) || id.equals(q) ? 0 : called.startsWith(q) || id.startsWith(q) ? 1 : 2;
    }

    void move(int by) {
        if (shown.isEmpty()) return;
        picked = picked < 0 ? (by > 0 ? 0 : shown.size() - 1) : Math.floorMod(picked + by, shown.size());
        if (picked < first) first = picked;
        if (picked >= first + MAX) first = picked - MAX + 1;
    }

    boolean scroll(double mx, double my, int by) {
        if (menu.scroll(by)) return true;
        if (!inside(mx, my)) return false;
        first = Math.max(0, Math.min(Math.max(0, shown.size() - MAX), first + by));
        return true;
    }

    int left() {
        return x0;
    }

    int right() {
        return x1;
    }

    int bottom() {
        return y1;
    }

    /** The option chosen with the arrows, or null. */
    Suggest.Option picked() {
        return picked >= 0 && picked < shown.size() ? shown.get(picked) : null;
    }

    boolean inside(double mx, double my) {
        return menu.visible() || visible() && mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    Suggest.Option at(double my) {
        int i = (int) ((my - y0 - 2) / ROW) + first;
        return i >= 0 && i < shown.size() ? shown.get(i) : null;
    }

    void render(GuiGraphics g, Font font, int mx, int my, int right, int bottom) {
        menu.render(g, font, mx, my);
        if (!visible() || menu.visible()) return;
        boolean nothing = shown.isEmpty(); // then one line says so
        int n = nothing ? 1 : Math.min(MAX, shown.size());
        if (nearY >= 0) {
            right = (int) Math.clamp(nearX + 130, 330, Math.max(330, g.guiWidth() - 6));
            bottom = (int) Math.clamp(nearY + (n + 1) * ROW + 10, 60, g.guiHeight() - 6);
        }
        x1 = tries != null && aside ? g.guiWidth() - 6 : right; // beside the picture, which shows it
        x0 = tries != null && aside ? x1 - 166 : Math.max(60, right - 260);
        y1 = bottom;
        y0 = bottom - n * ROW - 4;
        int ask = asks ? ROW + 3 : 0;
        Suggest.Option under = inside(mx, my) ? at(my) : null;
        if (under != null || picked() != null) attempt(under != null ? under : picked());
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        Ui.panel(g, x0 - 2, y0 - 2, x1 + 2, y1 + 2);
        Ui.panel(g, x0 - 2, y0 - 2, x1 + 2, y1 + 2); // twice: no text may show through
        if (asks) {
            Ui.panel(g, x0 - 2, y0 - ask - 2, x1 + 2, y0 - 1);
            boolean none = query.isEmpty();
            String words = none ? Component.translatable("mce.editor.pick").getString() : query + "_";
            g.drawString(font, words, x0 + 4, y0 - ask + 1, none ? Ui.muted() : Ui.gold());
        }
        if (nothing) g.drawString(font, Component.translatable("mce.editor.pick.none"), x0 + 4, y0 + 3, Ui.muted());
        for (int i = 0; i < n && !nothing; i++) {
            Suggest.Option o = shown.get(first + i);
            int y = y0 + 2 + i * ROW;
            boolean hover = mx >= x0 && mx < x1 && my >= y && my < y + ROW;
            if (first + i == picked || hover) g.fill(x0, y, x1, y + ROW, Ui.picked());
            // the name comes first; an id is said beside it only where two things may have the same name
            boolean words = asks && !o.label().isEmpty() && !o.label().startsWith("3D ");
            boolean bare = words && !o.value().matches("(?!mce:)[a-z0-9_.-]+:[a-z0-9_./-]+");
            String value = font.plainSubstrByWidth(words ? o.label() : o.value(), x1 - x0 - 12);
            g.drawString(font, value, x0 + 4, y + 1, Ui.text());
            int room = x1 - x0 - font.width(value) - 20;
            if (room > 20 && !bare) {
                String more = font.plainSubstrByWidth(words ? o.value() : o.label(), room);
                g.drawString(font, more, x1 - 6 - font.width(more), y + 1, Ui.muted());
            }
        }
        if (shown.size() > MAX) {
            int h = y1 - y0;
            int bar = Math.max(6, h * MAX / shown.size());
            int top = y0 + (h - bar) * first / (shown.size() - MAX);
            g.fill(x1 - 2, top, x1, top + bar, Ui.gold());
        }
        g.pose().popPose();
    }
}
