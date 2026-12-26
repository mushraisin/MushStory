package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.effect.EffectSketch;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.EffectDef;
import dev.mce.editor.EffectFields.Field;
import dev.mce.editor.EffectFields.Kind;
import dev.mce.editor.EffectFields.Tab;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/** All about one kind of particles (D61): its shape and colours, how they come and how they move. */
final class EffectPanel {
    static final int WIDTH = 176;
    private static final int ROW = 15, VALUE = 72, TABS = 18, CELL = 20, COLUMNS = 8;

    /** What the panel asks of the window. */
    interface Host {
        /** Before a change that is one step to undo. */
        void begin();

        void changed();

        /** A picture of one's own for this layer. */
        void picture();
    }

    private final Host host;
    private final ColorBox colors = new ColorBox();
    private JsonObject layer;
    private Tab tab = Tab.LOOK;
    private int left, top;
    private Field held;
    private int axis;
    private double fromX, start;
    private boolean moved;
    private String typed; // null: not typing

    EffectPanel(Host host) {
        this.host = host;
    }

    void layout(int left, int top) {
        this.left = left;
        this.top = top;
    }

    void show(JsonObject layer) {
        if (layer == this.layer) return;
        enter();
        colors.close();
        this.layer = layer;
    }

    private List<Field> fields() {
        return EffectFields.shown(tab, layer);
    }

    private int rows() {
        return top + TABS + (tab == Tab.LOOK ? 2 * CELL + 6 : 4);
    }

    private int bottom() {
        return rows() + fields().size() * ROW + 4;
    }

    boolean over(double mx, double my) {
        return layer != null && mx >= left && mx < left + WIDTH && my >= top && my < bottom() || colors.over(mx, my);
    }

    private Field at(double my) {
        int i = (int) Math.floor((my - rows()) / ROW);
        List<Field> all = fields();
        return i >= 0 && i < all.size() ? all.get(i) : null;
    }

    private int shape(double mx, double my) {
        int c = (int) Math.floor((mx - left - 8) / CELL), r = (int) Math.floor((my - top - TABS - 2) / CELL);
        return tab == Tab.LOOK && c >= 0 && c < COLUMNS && r >= 0 && r < 2 ? r * COLUMNS + c : -1;
    }

    // --- the mouse ---

    boolean click(double mx, double my, int button) {
        enter();
        if (colors.click(mx, my)) return true;
        if (!over(mx, my)) return false;
        if (my < top + TABS) {
            tab = Tab.values()[Math.clamp((int) ((mx - left) / (WIDTH / 3.0)), 0, 2)];
            return true;
        }
        int shape = shape(mx, my);
        if (shape >= 0) {
            host.begin();
            layer.addProperty("shape", EffectDef.Shape.values()[shape].id);
            layer.remove("picture");
            host.changed();
            return true;
        }
        Field f = at(my);
        if (f == null) return true;
        boolean cross = mx >= left + WIDTH - 15 && clears(f);
        if (cross) {
            host.begin();
            layer.remove(f.name());
            host.changed();
            return true;
        }
        switch (f.kind()) {
            case FLAG -> {
                host.begin();
                if (EffectFields.flag(layer, f.name())) layer.remove(f.name());
                else layer.addProperty(f.name(), true);
                host.changed();
            }
            case AREA -> {
                host.begin();
                String now = area();
                if (now.equals("ring")) layer.remove("from");
                else layer.addProperty("from", now.equals("ball") ? "box" : "ring");
                host.changed();
            }
            case PICTURE -> host.picture();
            case COLOR -> {
                int low = (int) Math.min(my - 10, top + 300 - ColorBox.HEIGHT);
                colors.open(left - 138, Math.max(26, low), color(f), host::begin, rgb -> {
                    layer.addProperty(f.name(), ColorBox.hex(rgb));
                    host.changed();
                });
            }
            default -> {
                held = f;
                axis = f.kind() == Kind.THREE ? Math.clamp((int) ((mx - value()) / (VALUE / 3.0)), 0, 2) : -1;
                fromX = mx;
                start = EffectFields.number(layer, f, axis);
                moved = false;
            }
        }
        return true;
    }

    /** Set, and may go back to nothing. */
    private boolean clears(Field f) {
        return layer.has(f.name()) && List.of("colorEnd", "sizeEnd", "picture").contains(f.name());
    }

    private int value() {
        return left + WIDTH - VALUE - 16;
    }

    boolean drag(double mx, double my) {
        if (colors.drag(mx, my)) return true;
        if (held == null || typed != null) return false;
        if (!moved && Math.abs(mx - fromX) < 2) return true;
        if (!moved) host.begin();
        moved = true;
        double step = held.step() * (Mods.shift() ? 0.1 : 1);
        EffectFields.set(layer, held, axis, start + (mx - fromX) * step);
        host.changed();
        return true;
    }

    void release() {
        colors.release();
        if (held == null || typed != null) return;
        if (moved) held = null;
        else typed = ""; // a click without pulling is for typing
    }

    // --- the keyboard ---

    boolean type(char c) {
        if (colors.type(c)) return true;
        if (typed == null) return false;
        if (typed.length() < 12) typed += c;
        return true;
    }

    boolean key(int code) {
        if (colors.key(code)) return true;
        if (typed == null) return false;
        switch (code) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> enter();
            case GLFW.GLFW_KEY_ESCAPE -> stop();
            case GLFW.GLFW_KEY_BACKSPACE -> typed = typed.substring(0, Math.max(0, typed.length() - 1));
            default -> {}
        }
        return true;
    }

    private void stop() {
        typed = null;
        held = null;
    }

    void enter() {
        if (typed != null && typed.strip().matches("-?\\d*[.,]?\\d+")) {
            host.begin();
            double v = Double.parseDouble(typed.strip().replace(',', '.'));
            EffectFields.set(layer, held, axis, held.kind() == Kind.TICKS ? v * 20 : v);
            host.changed();
        }
        stop();
    }

    // --- drawing ---

    private String area() {
        return layer.has("from") ? layer.get("from").getAsString() : "ball";
    }

    private int color(Field f) {
        return EffectFields.color(layer, f.name())
                .or(() -> EffectFields.color(layer, "color"))
                .orElse(0xFFFFFF);
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (layer == null) return;
        Ui.panel(g, left, top, left + WIDTH, bottom());
        boolean mine = over(mx, my) && !colors.over(mx, my);
        for (Tab t : Tab.values()) {
            int x0 = left + t.ordinal() * WIDTH / 3, x1 = left + (t.ordinal() + 1) * WIDTH / 3;
            boolean hot = mine && my < top + TABS && mx >= x0 && mx < x1;
            int color = t == tab ? Ui.gold() : hot ? Ui.text() : Ui.soft();
            String name = I18n.get("mce.editor.effect.tab." + t.name().toLowerCase(Locale.ROOT));
            Ui.centered(g, font, Ui.fit(font, name, WIDTH / 3 - 4), (x0 + x1) / 2f, top + 5, color);
            if (t == tab) g.fill(x0 + 6, top + TABS - 2, x1 - 6, top + TABS - 1, Ui.gold());
        }
        if (tab == Tab.LOOK) shapes(g, mine ? shape(mx, my) : -1);
        Field hot = mine && my >= rows() ? at(my) : null;
        int y = rows();
        for (Field f : fields()) {
            line(g, font, f, y, f == hot);
            y += ROW;
        }
        if (hot != null && typed == null) hint(g, font, hot, my);
        colors.render(g, font, mx, my);
    }

    private void shapes(GuiGraphics g, int hot) {
        String now = layer.has("picture")
                ? ""
                : layer.has("shape") ? layer.get("shape").getAsString() : "soft";
        for (EffectDef.Shape s : EffectDef.Shape.values()) {
            int i = s.ordinal(), x = left + 8 + i % COLUMNS * CELL, y = top + TABS + 2 + i / COLUMNS * CELL;
            boolean picked = s.id.equals(now);
            if (picked || i == hot) g.fill(x, y, x + CELL - 1, y + CELL - 1, picked ? Ui.picked() : Ui.HOVER);
            if (picked) Ui.frame(g, x, y, x + CELL - 1, y + CELL - 1, Ui.gold());
            EffectDef.Look look = look(s);
            EffectSketch.icon(
                    g, look, x + CELL / 2f - 0.5f, y + CELL / 2f - 0.5f, CELL - 5, picked ? Ui.gold() : Ui.text());
        }
    }

    private static EffectDef.Look look(EffectDef.Shape s) {
        return new EffectDef.Look(
                s, Optional.empty(), 0xFFFFFF, Optional.empty(), 1, 1, Optional.empty(), 0, false, false, 1);
    }

    private void line(GuiGraphics g, Font font, Field f, int y, boolean hot) {
        int x = value(), right = x + VALUE;
        if (hot) g.fill(left + 2, y, left + WIDTH - 2, y + ROW - 1, Ui.HOVER);
        String word = f.name().equals("count") && EffectFields.flag(layer, "burst") ? "at_once" : f.name();
        g.drawString(
                font, Ui.fit(font, FormWords.field("layer", word), x - left - 9), left + 6, y + 3, Ui.text(), false);
        switch (f.kind()) {
            case FLAG -> FormPaint.toggle(g, x + 2, y + 2, EffectFields.flag(layer, f.name()));
            case COLOR -> {
                boolean own = layer.has(f.name());
                Ui.frame(g, x, y + 1, right, y + ROW - 2, hot ? Ui.text() : Ui.line());
                g.fill(
                        x + 1,
                        y + 2,
                        right - 1,
                        y + ROW - 3,
                        own || f.name().equals("color") ? 0xFF000000 | color(f) : Ui.inset());
                if (!own && f.name().equals("colorEnd"))
                    Ui.centered(g, font, I18n.get("mce.editor.effect.same"), (x + right) / 2f, y + 4, Ui.muted());
            }
            case AREA -> box(g, font, x, y, VALUE, EditorText.value("from", area()), false);
            case PICTURE -> {
                String p = layer.has("picture")
                        ? layer.get("picture").getAsString()
                        : I18n.get("mce.editor.effect.no_picture");
                box(g, font, x, y, VALUE, p.substring(p.lastIndexOf('/') + 1), false);
            }
            default -> {
                int n = f.kind() == Kind.THREE ? 3 : 1, w = VALUE / n;
                for (int i = 0; i < n; i++) {
                    boolean mine = typed != null && f == held && (n == 1 || i == axis);
                    box(
                            g,
                            font,
                            x + i * w,
                            y,
                            w - (n == 1 ? 0 : 1),
                            mine ? typed + "_" : text(f, n == 1 ? -1 : i),
                            mine);
                }
            }
        }
        if (clears(f)) Icon.CROSS.draw(g, left + WIDTH - 13, y + 3, hot ? Ui.red() : Ui.off());
    }

    private static void box(GuiGraphics g, Font font, int x, int y, int w, String text, boolean typing) {
        Ui.inset(g, x, y + 1, x + w, y + ROW - 1);
        if (typing) Ui.frame(g, x, y + 1, x + w, y + ROW - 1, Ui.gold());
        g.drawString(font, Ui.fit(font, text, w - 3), x + 2, y + 4, typing ? Ui.gold() : Ui.text(), false);
    }

    private String text(Field f, int axis) {
        double v = EffectFields.number(layer, f, axis);
        if (f.kind() == Kind.TICKS && f.name().equals("every") && v == 0) return I18n.get("mce.editor.effect.once");
        String s = String.format(Locale.ROOT, "%.2f", f.kind() == Kind.TICKS ? v / 20 : v)
                .replaceAll("\\.?0+$", "");
        return f.kind() == Kind.TICKS ? s + " " + I18n.get("mce.editor.key.seconds") : s;
    }

    /** One line about what is under the mouse, beside the panel. */
    private void hint(GuiGraphics g, Font font, Field f, double my) {
        String key = "mce.editor.effect.hint." + f.name();
        if (!I18n.exists(key)) return;
        String s = I18n.get(key);
        int w = font.width(s) + 10, x = left - w - 3, y = (int) my - 7;
        Ui.panel(g, x, y, x + w, y + 15);
        g.drawString(font, s, x + 5, y + 4, Ui.soft(), false);
    }
}
