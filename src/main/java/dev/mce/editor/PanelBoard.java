package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.play.PanelPaint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.PanelDef;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/** The screen of the player in the middle of the editor (D236): its parts are pulled with the mouse and by their corner. */
final class PanelBoard {
    /** So large the interface of the game is on usual screens. */
    private static final int[][] SCREENS = {{427, 240}, {640, 360}, {320, 240}};

    private static final int CORNER = 6, SNAP = 3, GOLD = 0xFFFFD966, LINE = 0x90FFD966;

    private final PanelPlan plan;
    private PanelDef def;
    private int screen;
    private float x, y, k = 1;
    private int left, top, right, bottom;

    /** What is held: a part, and whether by its corner. */
    private int held = -1;

    private boolean corner, moved;
    private double fromX, fromY;
    private int wasX, wasY, wasW, wasH;
    /** The lines it has stuck to, or -1. */
    private int lineX = -1, lineY = -1;

    PanelBoard(PanelPlan plan) {
        this.plan = plan;
    }

    void screen() {
        screen = (screen + 1) % SCREENS.length;
    }

    int wide() {
        return SCREENS[screen][0];
    }

    int high() {
        return SCREENS[screen][1];
    }

    void place(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        k = Math.min((right - left) / (float) wide(), (bottom - top) / (float) high());
        x = left + (right - left - wide() * k) / 2;
        y = top + (bottom - top - high() * k) / 2;
    }

    private void read() {
        PanelDef.CODEC.parse(JsonOps.INSTANCE, plan.tree.doc).result().ifPresent(d -> def = d);
    }

    private double inX(double mx) {
        return (mx - x) / k;
    }

    private double inY(double my) {
        return (my - y) / k;
    }

    boolean over(double mx, double my) {
        return mx >= left && mx < right && my >= top && my < bottom;
    }

    // --- the mouse ---

    private boolean has(int i, double px, double py, int more) {
        if (def == null || i < 0 || i >= def.parts().size()) return false;
        PanelDef.Part p = def.parts().get(i);
        int a = p.left(wide()), b = p.top(high());
        return px >= a - more && px < a + p.width() + more && py >= b - more && py < b + p.height() + more;
    }

    private boolean cornerOf(int i, double px, double py) {
        if (!has(i, px, py, CORNER)) return false;
        PanelDef.Part p = def.parts().get(i);
        return px >= p.left(wide()) + p.width() - 3 && py >= p.top(high()) + p.height() - 3;
    }

    /** The chosen one goes first, so that it can be pulled from under others. */
    private int at(double px, double py) {
        int on = plan.picked();
        if (cornerOf(on, px, py) || has(on, px, py, 0) && def.parts().get(on).kind() != PanelDef.Kind.BOX) return on;
        for (int i = def == null ? -1 : def.parts().size() - 1; i >= 0; i--) if (has(i, px, py, 0)) return i;
        return -1;
    }

    boolean press(double mx, double my) {
        if (!over(mx, my)) return false;
        read();
        double px = inX(mx), py = inY(my);
        int i = at(px, py);
        if (i < 0) return true;
        corner = i == plan.picked() && cornerOf(i, px, py);
        plan.pick(i);
        held = i;
        moved = false;
        fromX = px;
        fromY = py;
        PanelDef.Part p = def.parts().get(i);
        wasX = p.left(wide());
        wasY = p.top(high());
        wasW = p.width();
        wasH = p.height();
        return true;
    }

    boolean drag(double mx, double my) {
        if (held < 0) return false;
        double dx = inX(mx) - fromX, dy = inY(my) - fromY;
        if (!moved && Math.abs(dx) + Math.abs(dy) < 2) return true;
        if (!moved) plan.tree.history.remember(plan.tree);
        moved = true;
        lineX = lineY = -1;
        int gx = (int) Math.round(dx), gy = (int) Math.round(dy);
        if (corner) {
            put(held, wasX, wasY, Math.max(2, snapX(wasX + wasW + gx) - wasX), Math.max(1, snapY(wasY + wasH + gy) - wasY));
            return true;
        }
        int nx = wasX + gx, ny = wasY + gy;
        int a = snapX(nx) - nx, b = lineX < 0 ? snapX(nx + wasW / 2) - nx - wasW / 2 : a, c = lineX < 0 ? snapX(nx + wasW) - nx - wasW : b;
        int d = snapY(ny) - ny, e = lineY < 0 ? snapY(ny + wasH / 2) - ny - wasH / 2 : d, f = lineY < 0 ? snapY(ny + wasH) - ny - wasH : e;
        put(held, nx + c, ny + f, wasW, wasH);
        return true;
    }

    /** The middle of the screen and the edges of the others hold it; with Shift nothing does. */
    private int snapX(int v) {
        if (Screen.hasShiftDown()) return v;
        if (Math.abs(v - wide() / 2) <= SNAP) return lineX = wide() / 2;
        for (int i = 0; i < def.parts().size(); i++) {
            PanelDef.Part p = def.parts().get(i);
            if (i == held) continue;
            for (int to : new int[] {p.left(wide()), p.left(wide()) + p.width()}) if (Math.abs(v - to) <= SNAP - 1) return lineX = to;
        }
        return v;
    }

    private int snapY(int v) {
        if (Screen.hasShiftDown()) return v;
        if (Math.abs(v - high() / 2) <= SNAP) return lineY = high() / 2;
        for (int i = 0; i < def.parts().size(); i++) {
            PanelDef.Part p = def.parts().get(i);
            if (i == held) continue;
            for (int to : new int[] {p.top(high()), p.top(high()) + p.height()}) if (Math.abs(v - to) <= SNAP - 1) return lineY = to;
        }
        return v;
    }

    /** It keeps to the side of the screen it is nearest to, so it stands right on every screen. */
    private void put(int i, int px, int py, int w, int h) {
        JsonObject o = plan.part(i);
        int col = third(px + w / 2.0, wide()), row = third(py + h / 2.0, high());
        PanelDef.Side side = PanelDef.Side.values()[row * 3 + col];
        if (side == PanelDef.Side.MIDDLE) o.remove("side");
        else o.addProperty("side", side.id);
        o.add("at", two(px - (int) Math.round((wide() - w) * side.x), py - (int) Math.round((high() - h) * side.y)));
        o.add("size", two(w, h));
        plan.tree.dirty = true;
        read();
    }

    private static int third(double at, int of) {
        return Math.clamp((int) (at * 3 / of), 0, 2);
    }

    private static JsonArray two(int a, int b) {
        JsonArray out = new JsonArray();
        out.add(a);
        out.add(b);
        return out;
    }

    /** @return true when the document was changed */
    boolean release() {
        boolean did = held >= 0 && moved;
        held = lineX = lineY = -1;
        return did;
    }

    /** The arrows move it by one point. */
    boolean nudge(int dx, int dy) {
        read();
        int i = plan.picked();
        if (def == null || i < 0 || i >= def.parts().size()) return false;
        PanelDef.Part p = def.parts().get(i);
        plan.tree.history.remember(plan.tree);
        put(i, p.left(wide()) + dx, p.top(high()) + dy, p.width(), p.height());
        return true;
    }

    // --- the picture ---

    void render(GuiGraphics g, double mx, double my) {
        read();
        if (def == null) return;
        int x0 = Math.round(x), y0 = Math.round(y), x1 = Math.round(x + wide() * k), y1 = Math.round(y + high() * k);
        g.enableScissor(x0, y0, x1, y1);
        if (def.window()) g.fill(x0, y0, x1, y1, (int) (def.dim() * 255) << 24);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        double px = inX(mx), py = inY(my);
        int hot = held >= 0 ? held : over(mx, my) ? at(px, py) : -1, on = plan.picked();
        for (int i = 0; i < def.parts().size(); i++) {
            PanelDef.Part p = def.parts().get(i);
            PanelPaint.draw(g, p, wide(), high(), sample, PanelPaint.full(p, sample), false);
        }
        g.pose().translate(0, 0, 350);
        if (hot >= 0 && hot != on) frame(g, def.parts().get(hot), 0x90FFFFFF);
        if (on >= 0 && on < def.parts().size()) {
            PanelDef.Part p = def.parts().get(on);
            frame(g, p, GOLD);
            int a = p.left(wide()) + p.width(), b = p.top(high()) + p.height();
            g.fill(a - 2, b - 2, a + 3, b + 3, cornerOf(on, px, py) ? 0xFFFFFFFF : GOLD);
        }
        if (lineX >= 0) g.fill(lineX, 0, lineX + 1, high(), LINE);
        if (lineY >= 0) g.fill(0, lineY, wide(), lineY + 1, LINE);
        g.pose().popPose();
        g.disableScissor();
        Ui.frame(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, Ui.line());
    }

    private void frame(GuiGraphics g, PanelDef.Part p, int color) {
        int a = p.left(wide()), b = p.top(high());
        Ui.frame(g, a - 1, b - 1, a + p.width() + 1, b + p.height() + 1, color);
    }

    /** Numbers to look at: everything is partly full, the things are those the author carries. */
    private final PanelPaint.Source sample = new PanelPaint.Source() {
        @Override
        public Object of(String source, PanelDef.Part part) {
            return switch (source) {
                case "health" -> 13.0;
                case "food" -> 15.0;
                case "armor" -> 11.0;
                case "level", "items", "day" -> 7.0;
                case "chosen" -> 1.0;
                case "hour" -> 8.5;
                default -> part.most() > 0 ? part.most() * 0.6 : 60.0;
            };
        }

        @Override
        public double most(String source) {
            return source.matches("health|food|armor") ? 20 : source.equals("chosen") ? 9 : source.equals("hour") ? 24 : 100;
        }

        @Override
        public ItemStack slot(int slot) {
            var p = Minecraft.getInstance().player;
            return slot < 0 ? p.getMainHandItem() : p.getInventory().getItem(slot);
        }

        @Override
        public boolean chosen(int slot) {
            return slot == 0 && !def.window();
        }

        @Override
        public UnaryOperator<String> text() {
            return key -> plan.tree.text.getOrDefault(key, "");
        }
    };
}
