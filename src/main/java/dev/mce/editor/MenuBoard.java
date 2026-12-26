package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.menu.MenuPart;
import dev.mce.client.ui.Ui;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.gui.GuiGraphics;

/** The things of the main menu under the mouse: picked, moved, made larger (D71). */
final class MenuBoard {
    private static final int GRIP = 4, SNAP = 4;

    JsonObject doc;
    /** The number of the picked thing, -1 for the background. */
    int picked = -1;

    private final Deque<String> undo = new ArrayDeque<>();
    private int held; // 0 nothing, 1 the thing, 2 its right side, 3 its lower side, 4 both
    private double fromX, fromY;
    private int left, top, wide, high;
    private boolean moved;
    private int lineX = -1, lineY = -1;

    MenuBoard(JsonObject doc) {
        this.doc = doc;
        if (!doc.has("parts")) doc.add("parts", new JsonArray());
    }

    JsonArray parts() {
        return doc.getAsJsonArray("parts");
    }

    JsonObject part() {
        return picked < 0 || picked >= parts().size()
                ? null
                : parts().get(picked).getAsJsonObject();
    }

    /** Before a change that can be taken back. */
    void remember() {
        String now = doc.toString();
        if (now.equals(undo.peek())) return;
        undo.push(now);
        if (undo.size() > 100) undo.removeLast();
    }

    boolean back() {
        if (undo.isEmpty()) return false;
        doc = com.google.gson.JsonParser.parseString(undo.pop()).getAsJsonObject();
        if (picked >= parts().size()) picked = -1;
        return true;
    }

    void add(JsonObject o) {
        remember();
        parts().add(o);
        picked = parts().size() - 1;
    }

    void remove() {
        if (part() == null) return;
        remember();
        parts().remove(picked);
        picked = -1;
    }

    void copy(int width, int height) {
        if (part() == null) return;
        JsonObject o = part().deepCopy();
        MenuPart p = MenuPart.of(o);
        MenuPart.place(o, p.left(width), Math.min(height - p.h(), p.top(height) + p.h() + 6), width, height);
        add(o);
    }

    void nudge(int dx, int dy, int width, int height) {
        if (part() == null) return;
        remember();
        MenuPart p = MenuPart.of(part());
        MenuPart.place(part(), p.left(width) + dx, p.top(height) + dy, width, height);
    }

    /** The upper one at this point; true when it is another one than before. */
    boolean press(double mx, double my, int width, int height) {
        int before = picked;
        held = 0;
        moved = false;
        if (part() != null) {
            MenuPart p = MenuPart.of(part());
            int x1 = p.left(width) + p.w(), y1 = p.top(height) + p.h();
            boolean r = Math.abs(mx - x1) <= GRIP && my >= y1 - p.h() - GRIP && my <= y1 + GRIP;
            boolean b = Math.abs(my - y1) <= GRIP && mx >= x1 - p.w() - GRIP && mx <= x1 + GRIP;
            held = r && b ? 4 : r ? 2 : b ? 3 : 0;
        }
        if (held == 0) {
            picked = -1;
            for (int i = 0; i < parts().size(); i++) {
                MenuPart p = MenuPart.of(parts().get(i).getAsJsonObject());
                int x = p.left(width), y = p.top(height);
                if (mx >= x && mx < x + p.w() && my >= y && my < y + p.h()) picked = i;
            }
            if (picked >= 0) held = 1;
        }
        if (part() != null) {
            MenuPart p = MenuPart.of(part());
            left = p.left(width);
            top = p.top(height);
            wide = p.w();
            high = p.h();
        }
        fromX = mx;
        fromY = my;
        return picked != before;
    }

    /** @param free with Shift nothing pulls it to the others */
    boolean drag(double mx, double my, int width, int height, boolean free) {
        JsonObject o = part();
        if (held == 0 || o == null) return false;
        int dx = (int) Math.round(mx - fromX), dy = (int) Math.round(my - fromY);
        if (!moved && Math.abs(dx) + Math.abs(dy) < 2) return true;
        if (!moved) remember();
        moved = true;
        lineX = lineY = -1;
        int x = left, y = top, w = wide, h = high;
        if (held == 1) {
            x += dx;
            y += dy;
            if (!free) {
                x += pull(x, w, width, true, width, height);
                y += pull(y, h, height, false, width, height);
            }
            x = Math.clamp(x, 4 - w, width - 4);
            y = Math.clamp(y, 4 - h, height - 4);
        } else {
            if (held != 3) w = Math.clamp(w + dx, 8, width);
            if (held != 2) h = Math.clamp(h + dy, 8, height);
        }
        o.addProperty("w", w);
        o.addProperty("h", h);
        MenuPart.place(o, x, y, width, height);
        return true;
    }

    /** How far to the nearest line: the middle of the screen, or an edge or the middle of another thing. */
    private int pull(int at, int size, int screen, boolean across, int width, int height) {
        int best = SNAP + 1, line = -1;
        for (int i = -1; i < parts().size(); i++) {
            if (i == picked) continue;
            int from = 0, to = screen;
            if (i >= 0) {
                MenuPart p = MenuPart.of(parts().get(i).getAsJsonObject());
                from = across ? p.left(width) : p.top(height);
                to = from + (across ? p.w() : p.h());
            }
            int[][] pairs = {{from, at}, {(from + to) / 2, at + size / 2}, {to, at + size}};
            for (int k = i < 0 ? 1 : 0; k < (i < 0 ? 2 : 3); k++) {
                int off = pairs[k][0] - pairs[k][1];
                if (Math.abs(off) >= Math.abs(best)) continue;
                best = off;
                line = pairs[k][0];
            }
        }
        if (line < 0) return 0;
        if (across) lineX = line;
        else lineY = line;
        return best;
    }

    boolean release() {
        boolean was = held != 0;
        held = 0;
        lineX = lineY = -1;
        return was;
    }

    boolean busy() {
        return held != 0 && moved;
    }

    void render(GuiGraphics g, int width, int height) {
        if (lineX >= 0) g.fill(lineX, 0, lineX + 1, height, Ui.fade(Ui.blue(), 0.7f));
        if (lineY >= 0) g.fill(0, lineY, width, lineY + 1, Ui.fade(Ui.blue(), 0.7f));
        if (part() == null) return;
        MenuPart p = MenuPart.of(part());
        int x0 = p.left(width), y0 = p.top(height), x1 = x0 + p.w(), y1 = y0 + p.h();
        Ui.frame(g, x0 - 2, y0 - 2, x1 + 2, y1 + 2, Ui.gold());
        Ui.disc(g, x1 + 1, (y0 + y1) / 2f, 2.6f, Ui.gold());
        Ui.disc(g, (x0 + x1) / 2f, y1 + 1, 2.6f, Ui.gold());
        Ui.disc(g, x1 + 1, y1 + 1, 3.2f, Ui.text());
    }
}
