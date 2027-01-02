package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The little pictures at the end of a line of a form: look, open, move, remove (D93). */
record FormIcons(FormView form) {
    enum Does {
        WINDOW,
        LOOK,
        UP,
        OPEN,
        SHOW,
        COPY,
        REMOVE;

        Component words() {
            return Component.translatable("mce.editor.tip." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final int WIDE = 14;

    /** Can go before the one above it. */
    private static boolean moves(Form.Line l) {
        return l.sort() == Form.Sort.PIECE && l.row().index() > 0;
    }

    private boolean has(Form.Line l, Does d) {
        boolean piece = l.sort() == Form.Sort.PIECE;
        return switch (d) {
            case WINDOW -> piece && form.open != null && (PartScreen.inner(form.tree, l.row()) != null || Asks.has(l.row().value()));
            case LOOK -> piece && Trial.can(form.tree, l.row());
            case UP -> moves(l);
            case OPEN -> form.link(l) != null;
            case SHOW -> form.shown(l).filter(Spots.Spot::seen).isPresent();
            case COPY -> piece;
            case REMOVE -> l.extra();
        };
    }

    /** How many icons stand between this one and the right edge. */
    private int after(Form.Line l, Does d) {
        int n = 0;
        for (Does other : Does.values()) if (other.ordinal() > d.ordinal() && has(l, other)) n++;
        return n;
    }

    /** Where an icon starts: the shown ones stand close to the right edge, one after another. */
    private int x(Form.Line l, Does d) {
        return form.right - 4 - WIDE * (after(l, d) + 1);
    }

    /** What a click there would do, or null. */
    Does at(Form.Line l, double mx) {
        for (Does d : Does.values()) {
            int x = x(l, d);
            if (has(l, d) && mx >= x && mx < x + WIDE) return d;
        }
        return null;
    }

    /** Where the words of a line have to end. */
    int edge(Form.Line l) {
        int n = 0;
        for (Does d : Does.values()) if (has(l, d)) n++;
        return form.right - 4 - WIDE * n - 8;
    }

    void draw(GuiGraphics g, Form.Line l, int y, boolean hot, int mx) {
        Does over = hot ? at(l, mx) : null;
        for (Does d : Does.values()) {
            if (!has(l, d)) continue;
            Icon icon = switch (d) {
                case WINDOW -> Icon.PENCIL;
                case LOOK -> Icon.PLAY;
                case UP -> Icon.UP;
                case OPEN -> Icon.LINK;
                case SHOW -> Icon.EYE;
                case COPY -> Icon.COPY;
                case REMOVE -> Icon.CROSS;
            };
            int ink = over == d ? (d == Does.REMOVE ? Ui.red() : Ui.green()) : hot ? Ui.soft() : Ui.off();
            icon.draw(g, x(l, d) + 3, y, ink);
        }
    }
}
