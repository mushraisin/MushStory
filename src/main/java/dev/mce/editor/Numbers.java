package dev.mce.editor;

import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import dev.mce.core.Look;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Marks;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The exact numbers of the picked part (D45): drag a number sideways, or click it and type. The face
 * has a field to drag a point in instead of handles on the body.
 */
final class Numbers {
    static final int WIDTH = 124;
    private static final int ROW = 13, PAD = 72;

    /** One number: which field of a key and which of its three. */
    private record Cell(String field, int axis, int x, int y, int width) {}

    private final Rig rig;
    private final Rig.Host host;
    private List<Cell> cells = List.of();
    private int x, top, bottom, padTop;
    private Cell held;
    private boolean pad, moved;
    private double from, value;
    private String typed; // null: not typing
    private Cell typing;

    Numbers(Rig rig, Rig.Host host) {
        this.rig = rig;
        this.host = host;
    }

    /** {@code shown}: without it there is nothing to click. */
    void layout(int width, int top, boolean shown) {
        x = width - WIDTH - 8;
        this.top = top;
        Part p = rig.part;
        cells = new ArrayList<>();
        int y = top + 20;
        if (p.onFace()) {
            if (p.face() != null) {
                padTop = y;
                if (p.pad()) y += PAD + 8;
                int n = p.face() == Face.LOOK || p.face() == Face.LIDS ? 2 : 3;
                for (int i = 0; i < n; i++, y += ROW) cells.add(new Cell("face", i, x + 4, y, WIDTH - 8));
            }
            if (p.feature() != null && p.feature() != Feature.LOOK) y = beside("facePos", 3, y);
            if (p.feature() != null) y = beside("faceSize", 2, y);
        } else if (p.bone() != null) {
            y = three("rot", y);
            if (p.moves()) y = three("pos", y + 4);
        }
        bottom = p.end() != null || missing() ? y + 54 : y + 4;
        if (!shown) {
            bottom = top;
            cells = List.of();
        }
        if (typing != null && cells.stream().noneMatch(typing::equals)) typing = null;
    }

    private int three(String field, int y) {
        for (int i = 0; i < 3; i++) cells.add(new Cell(field, i, x + 4, y + 11 + i * ROW, WIDTH - 8));
        return y + 11 + 3 * ROW;
    }

    /** Short numbers in one line, under their name. */
    private int beside(String field, int n, int y) {
        int w = (WIDTH - 9) / n;
        for (int i = 0; i < n; i++) cells.add(new Cell(field, i, x + 5 + i * w, y + 14, w));
        return y + 14 + ROW;
    }

    private static boolean beside(Cell c) {
        return c.field.startsWith("face") && !c.field.equals("face");
    }

    /** The skin of this body has no such part, so nothing will be seen. */
    private boolean missing() {
        Marks m = host.pose().places();
        if (rig.part.face() == Face.BROWS)
            return m.brows().filter(List::isEmpty).isPresent();
        Feature f = rig.part.feature();
        return f != null
                && f != Feature.LOOK
                && !m.equals(Marks.NONE)
                && FaceHandles.box(m, f).isEmpty();
    }

    int bottom() {
        return bottom;
    }

    boolean over(double mx, double my) {
        return mx >= x && my >= top && my < bottom;
    }

    private Cell at(double mx, double my) {
        for (Cell c : cells) if (mx >= c.x && mx < c.x + c.width && my >= c.y && my < c.y + ROW) return c;
        return null;
    }

    private boolean onPad(double mx, double my) {
        return rig.part.pad()
                && Math.abs(mx - x - WIDTH / 2.0) <= PAD / 2.0 + 3
                && my >= padTop - 3
                && my <= padTop + PAD + 3;
    }

    // --- values ---

    private double get(Cell c) {
        V3 v = rig.part.now(host.pose(), c.field);
        return c.axis == 0 ? v.x() : c.axis == 1 ? v.y() : v.z();
    }

    private void set(Cell c, double to) {
        V3 v = rig.part.now(host.pose(), c.field);
        double n = Math.max(
                c.field.equals("faceSize")
                        ? 0
                        : c.field.equals("face")
                                ? rig.part.face().least(c.axis)
                                : -Units.limit(c.field, c.axis),
                Math.min(Units.limit(c.field, c.axis), to));
        write(c.field, new V3(c.axis == 0 ? n : v.x(), c.axis == 1 ? n : v.y(), c.axis == 2 ? n : v.z()));
    }

    private void write(String field, V3 v) {
        if (rig.part.bone() != null) rig.write(field, rig.part.bone(), v);
        else if (field.equals("face")) host.set(field, rig.part.id(), v);
        else rig.write(field, rig.part, v);
    }

    /** All numbers of the picked part as if nobody touched it. */
    void zero() {
        if (cells.isEmpty()) return;
        host.begin();
        cells.stream().map(Cell::field).distinct().forEach(f -> write(f, Part.usual(f)));
    }

    // --- the mouse and the keyboard ---

    void click(double mx, double my, int button) {
        enter();
        moved = false;
        if (onPad(mx, my)) {
            host.begin();
            pad = true;
            if (button == 1) write("face", V3.ZERO);
            else drag(mx, my);
            return;
        }
        Cell c = at(mx, my);
        if (c == null) return;
        if (button == 1) {
            host.begin();
            set(c, Part.usual(c.field).x());
            return;
        }
        held = c;
        from = mx;
        value = get(c);
    }

    boolean busy() {
        return held != null || pad;
    }

    void drag(double mx, double my) {
        if (pad) {
            double a = Math.clamp((mx - x - WIDTH / 2.0) / (PAD / 2.0), -1, 1);
            double b = Math.clamp((padTop + PAD / 2.0 - my) / (PAD / 2.0), -1, 1);
            V3 v = rig.part.now(host.pose(), "face");
            boolean pair = rig.part.face() != Face.LOOK && rig.part.face() != Face.MOUTH;
            // lids and brows go up and down together, sideways one goes farther than the other
            double up = rig.part.face() == Face.LIDS ? -b : b;
            write(
                    "face",
                    pair
                            ? new V3(round(Math.clamp(up - a, -1, 1)), round(Math.clamp(up + a, -1, 1)), v.z())
                            : rig.part.face() == Face.MOUTH
                                    ? new V3(round(Math.max(0, -b)), round(a), v.z())
                                    : new V3(round(a), round(b), v.z()));
            return;
        }
        if (held == null || !moved && Math.abs(mx - from) < 2) return;
        if (!moved) host.begin();
        moved = true;
        double to = value + (mx - from) * Units.step(held.field, held.axis) * (Mods.shift() ? 0.1 : 1),
                snap = Units.snap(held.field, held.axis);
        set(held, Mods.ctrl() && snap > 0 ? Math.round(to / snap) * snap : to);
    }

    private static double round(double v) {
        return Math.round(v * 20) / 20.0;
    }

    void release() {
        if (held != null && !moved) { // a click without pulling is for typing
            typing = held;
            typed = "";
        }
        held = null;
        pad = false;
    }

    boolean scroll(double mx, double my, int way) {
        Cell c = at(mx, my);
        if (c == null || way == 0) return false;
        host.begin();
        set(
                c,
                get(c)
                        + way
                                * (Units.percent(c.field)
                                        ? 0.05
                                        : c.field.equals("pos")
                                                ? 0.5
                                                : c.field.equals("rot") || c.axis == 2 ? 1 : 0.1));
        return true;
    }

    boolean typing() {
        return typing != null;
    }

    boolean type(char c) {
        if (typing == null) return false;
        if (c == ',') c = '.';
        if ((Character.isDigit(c) || c == '.' || c == '-') && typed.length() < 7) typed += c;
        return true;
    }

    /** True while a number is typed: no other keys then. */
    boolean key(int code) {
        if (typing == null) return false;
        switch (code) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> enter();
            case GLFW.GLFW_KEY_ESCAPE -> typing = null;
            case GLFW.GLFW_KEY_BACKSPACE -> typed = typed.substring(0, Math.max(0, typed.length() - 1));
            case GLFW.GLFW_KEY_TAB -> {
                int next = (cells.indexOf(typing) + 1) % cells.size();
                enter();
                typing = cells.get(next);
                typed = "";
            }
            default -> {}
        }
        return true;
    }

    /** Takes over what was typed. */
    private void enter() {
        Cell c = typing;
        typing = null;
        if (c == null || typed.isEmpty()) return;
        try {
            double v = Double.parseDouble(typed) / (Units.percent(c.field) ? 100 : 1);
            host.begin();
            set(c, v);
        } catch (NumberFormatException e) { // "-" or "1.2.3": as if nothing was typed
            typed = "";
        }
    }

    // --- drawing ---

    void render(GuiGraphics g, Font font, double mx, double my) {
        Part p = rig.part;
        Ui.panel(g, x, top, x + WIDTH, bottom);
        g.drawString(font, Ui.fit(font, p.name().getString(), WIDTH - 12), x + 6, top + 6, Ui.gold());
        if (p.end() != null || missing()) {
            int y = p.end() != null ? top + 20 : bottom - 52;
            String hint = p.end() != null ? "mce.editor.pose.end_hint" : "mce.editor.pose.missing";
            for (var line : font.split(Component.translatable(hint), WIDTH - 12)) {
                g.drawString(font, line, x + 6, y, Ui.muted(), false);
                y += 10;
            }
            if (p.end() != null) return;
        }
        if (p.pad()) pad(g, onPad(mx, my) || pad);
        String field = "";
        Cell hot = held != null ? held : at(mx, my);
        for (Cell c : cells) {
            boolean face = c.field.equals("face");
            if (!face && !c.field.equals(field))
                g.drawString(
                        font,
                        Component.translatable("mce.editor.pose." + c.field),
                        x + 6,
                        c.y - (beside(c) ? 11 : 10),
                        Ui.muted(),
                        false);
            field = c.field;
            if (beside(c)) small(g, font, c, c.equals(hot));
            else row(g, font, c, c.equals(hot), face);
        }
        if (hot != null && beside(hot) && typing == null)
            Rig.tip(g, font, I18n.get("mce.editor.pose." + hot.field + "." + "xyz".charAt(hot.axis)), mx, my);
    }

    private void row(GuiGraphics g, Font font, Cell c, boolean hot, boolean face) {
        boolean edit = c.equals(typing);
        int left = face ? x + 80 : x + 18, right = x + WIDTH - 5;
        g.fill(left, c.y, right, c.y + ROW - 2, edit ? Ui.deep(0xF0) : hot ? Ui.tone(Look.Tone.BUTTON) : Ui.inset());
        if (edit) Ui.frame(g, left, c.y, right, c.y + ROW - 2, Ui.gold());
        if (face) {
            String name = Component.translatable("mce.editor.face." + rig.part.id() + "." + "xyz".charAt(c.axis))
                    .getString();
            g.drawString(font, Ui.fit(font, name, 70), x + 6, c.y + 2, Ui.soft(), false);
        } else {
            g.fill(x + 6, c.y, left, c.y + ROW - 2, Ui.fade(Gizmo.COLORS[c.axis], 0.35f));
            Ui.centered(g, font, String.valueOf("XYZ".charAt(c.axis)), x + 12, c.y + 2, Gizmo.COLORS[c.axis]);
        }
        String text = edit
                ? typed + (System.currentTimeMillis() / 400 % 2 == 0 ? "_" : " ")
                : Units.show(c.field, c.axis, get(c));
        int color = edit ? Ui.text() : text.startsWith("0") && text.length() < 3 ? Ui.off() : Ui.text();
        g.drawString(font, text, right - 4 - font.width(text), c.y + 2, color, false);
    }

    private void small(GuiGraphics g, Font font, Cell c, boolean hot) {
        boolean edit = c.equals(typing);
        int right = c.x + c.width - 2;
        g.fill(c.x, c.y, right, c.y + ROW - 2, edit ? Ui.deep(0xF0) : hot ? Ui.tone(Look.Tone.BUTTON) : Ui.inset());
        if (edit) Ui.frame(g, c.x, c.y, right, c.y + ROW - 2, Ui.gold());
        String text = edit
                ? typed + (System.currentTimeMillis() / 400 % 2 == 0 ? "_" : " ")
                : Units.show(c.field, c.axis, get(c));
        boolean usual = get(c) == Part.usual(c.field).x();
        Ui.centered(g, font, text, (c.x + right) / 2f, c.y + 2, !edit && usual ? Ui.off() : Ui.text());
    }

    /** The field for the face: the point is where the eyes look, or how the mouth, lids and brows are. */
    private void pad(GuiGraphics g, boolean hot) {
        int x0 = x + (WIDTH - PAD) / 2, y0 = padTop, half = PAD / 2;
        g.fill(x0, y0, x0 + PAD, y0 + PAD, Ui.inset());
        Ui.frame(g, x0, y0, x0 + PAD, y0 + PAD, hot ? Ui.soft() : Ui.line());
        g.fill(x0 + half, y0 + 3, x0 + half + 1, y0 + PAD - 3, 0x28FFFFFF);
        g.fill(x0 + 3, y0 + half, x0 + PAD - 3, y0 + half + 1, 0x28FFFFFF);
        V3 v = rig.part.now(host.pose(), "face");
        double a = v.x(), b = v.y();
        switch (rig.part.face()) {
            case LIDS -> {
                a = (v.y() - v.x()) / 2;
                b = -(v.x() + v.y()) / 2;
            }
            case BROWS -> {
                a = (v.y() - v.x()) / 2;
                b = (v.x() + v.y()) / 2;
            }
            case MOUTH -> {
                a = v.y();
                b = -v.x();
            }
            default -> {}
        }
        float px = (float) (x0 + half + Math.clamp(a, -1, 1) * (half - 5));
        float py = (float) (y0 + half - Math.clamp(b, -1, 1) * (half - 5));
        Ui.disc(g, px, py, 4, Ui.gold());
        Ui.ring(g, px, py, 4.5f, 1, 0, 360, Ui.deep(0xC0));
    }
}
