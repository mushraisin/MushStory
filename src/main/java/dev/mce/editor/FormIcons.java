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
            case WINDOW -> piece && form.open != null && PartScreen.inner(form.tree, l.row()) != null;
            case LOOK -> piece && Trial.can(form.tree, l.row());
            case UP -> moves(l);
            case OPEN -> form.link(l) != null;
            case SHOW -> form.shown(l).filter(Spots.Spot::seen).isPresent();
            case REMOVE -> l.extra();
        };
    }

    /** From the right edge of the form. */
    private static int from(Does d) {
        return switch (d) {
            case WINDOW -> 4 * WIDE + 4;
            case LOOK -> 3 * WIDE + 4;
            case UP, OPEN, SHOW -> 2 * WIDE + 4;
            case REMOVE -> WIDE + 4;
        };
    }

    /** What a click there would do, or null. */
    Does at(Form.Line l, double mx) {
        for (Does d : Does.values()) {
            int x = form.right - from(d);
            if (mx >= x && mx < (d == Does.REMOVE ? form.right : x + WIDE) && has(l, d)) return d;
        }
        return null;
    }

    /** Where the words of a line have to end. */
    int edge(Form.Line l) {
        Does left = has(l, Does.WINDOW) ? Does.WINDOW : has(l, Does.LOOK) ? Does.LOOK : Does.UP;
        return form.right - from(left) - 8;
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
                case REMOVE -> Icon.CROSS;
            };
            int ink = over == d ? (d == Does.REMOVE ? Ui.red() : Ui.green()) : hot ? Ui.soft() : Ui.off();
            icon.draw(g, form.right - from(d) + 3, y, ink);
        }
    }
}
