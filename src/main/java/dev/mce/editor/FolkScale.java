package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

/**
 * From enemies to friends as one bar over the picture (D281): where each step begins, where the players begin, and for
 * the chosen words while which steps they are said. All of it is pulled with the mouse.
 */
final class FolkScale {
    private static final int MOST = 100, TALL = 46, BAR = 12, USUAL = 5;
    private static final double[] FROM = {0, 20, 40, 65, 85};

    private final FolkPlan plan;
    private int left, top, right;
    /** A step, "start", "from" or "to"; empty when nothing is pulled. */
    private String pulled = "";

    private boolean moved;

    FolkScale(FolkPlan plan) {
        this.plan = plan;
    }

    void place(int left, int top, int right) {
        int wide = Math.min(560, right - left - 20);
        this.left = (left + right - wide) / 2;
        this.right = this.left + wide;
        this.top = top + 5;
    }

    private JsonObject doc() {
        return plan.tree.doc;
    }

    private record Step(double from, String name) {}

    private List<Step> steps() {
        List<Step> out = new ArrayList<>();
        for (var e : plan.list("steps")) out.add(new Step(number(e.getAsJsonObject(), "from", 0), plan.text(e.getAsJsonObject(), "name")));
        if (out.isEmpty()) for (int i = 0; i < FROM.length; i++) out.add(new Step(FROM[i], I18n.get("mce.play.standing." + i)));
        return out;
    }

    static double number(JsonObject o, String key, double usual) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : usual;
    }

    /** What it is called to be there. */
    String called(double much) {
        Step best = null;
        for (Step s : steps()) if (s.from <= much && (best == null || s.from >= best.from)) best = s;
        return best == null ? "" : best.name;
    }

    private int x(double much) {
        return (int) Math.round(left + 8 + (right - left - 16) * much / MOST);
    }

    private double much(double x) {
        double at = (x - left - 8) * MOST / (right - left - 16);
        int by = Screen.hasShiftDown() ? 1 : USUAL;
        return Math.clamp(Math.round(at / by) * by, 0, MOST);
    }

    /** What is said only at some steps, when the chosen card is such. */
    private JsonObject between() {
        Block b = plan.on.picked();
        return b != null && b.path().matches("(lines|chats)\\[\\d+]") && Form.row(plan.tree, b.path()) != null
                ? Form.row(plan.tree, b.path()).value().getAsJsonObject()
                : null;
    }

    private String at(double mx, double my) {
        if (my < top || my >= top + TALL || mx < left || mx >= right) return "";
        JsonObject o = between();
        int bar = top + 17;
        if (o != null && my >= bar + BAR) {
            double from = Math.abs(mx - x(number(o, "from", 0))), to = Math.abs(mx - x(number(o, "to", MOST)));
            return Math.min(from, to) > 9 ? "" : from < to ? "from" : "to";
        }
        if (my < bar) return Math.abs(mx - x(number(doc(), "start", 50))) < 9 ? "start" : "";
        List<Step> all = steps();
        for (int i = 0; i < all.size(); i++) if (all.get(i).from > 0 && Math.abs(mx - x(all.get(i).from)) < 6) return "" + i;
        return "";
    }

    boolean press(double mx, double my) {
        if (my < top || my >= top + TALL || mx < left || mx >= right) return false;
        plan.on.form.enter();
        pulled = at(mx, my);
        moved = false;
        if (pulled.isEmpty() && my >= top + 17 && my < top + 17 + BAR && doc().has("steps")) { // the step itself
            List<Step> all = steps();
            int best = -1;
            for (int i = 0; i < all.size(); i++) if (all.get(i).from <= much(mx) && (best < 0 || all.get(i).from >= all.get(best).from)) best = i;
            if (best >= 0) plan.on.added("steps[" + best + "]");
        }
        return true;
    }

    boolean drag(double mx) {
        if (pulled.isEmpty()) return false;
        if (!moved) plan.tree.history.remember(plan.tree);
        moved = true;
        double to = much(mx);
        switch (pulled) {
            case "start" -> doc().addProperty("start", to);
            case "from" -> between().addProperty("from", Math.min(to, number(between(), "to", MOST)));
            case "to" -> between().addProperty("to", Math.max(to, number(between(), "from", 0)));
            default -> {
                if (!doc().has("steps")) own();
                int i = Integer.parseInt(pulled);
                List<Step> all = steps();
                double low = i > 0 ? all.get(i - 1).from + 1 : 0, high = i + 1 < all.size() ? all.get(i + 1).from - 1 : MOST;
                doc().getAsJsonArray("steps").get(i).getAsJsonObject().addProperty("from", Math.clamp(to, Math.min(low, high), Math.max(low, high)));
            }
        }
        plan.tree.dirty = true;
        return true;
    }

    /** The usual steps become ones of the document, to be changed. */
    void own() {
        JsonArray all = new JsonArray();
        List<Step> usual = steps();
        for (Step s : usual) {
            JsonObject o = new JsonObject();
            o.addProperty("from", s.from);
            o.addProperty("name", plan.tree.newKey("name", s.name));
            all.add(o);
        }
        doc().add("steps", all);
        plan.tree.dirty = true;
    }

    boolean release() {
        boolean was = moved;
        pulled = "";
        moved = false;
        return was;
    }

    void render(GuiGraphics g, double mx, double my) {
        var font = Minecraft.getInstance().font;
        String hot = pulled.isEmpty() ? at(mx, my) : pulled;
        int bar = top + 17;
        Ui.panel(g, left, top, right, top + TALL);
        List<Step> all = steps();
        for (int i = 0; i < all.size(); i++) {
            int x0 = x(all.get(i).from), x1 = i + 1 < all.size() ? x(all.get(i + 1).from) : x(MOST);
            int tone = tone((all.get(i).from + (i + 1 < all.size() ? all.get(i + 1).from : MOST)) / 2);
            g.fill(x0, bar, x1, bar + BAR, 0xFF14161E);
            g.fill(x0 + 1, bar + 1, x1, bar + BAR - 1, tone);
            g.fill(x0 + 1, bar + 1, x1, bar + 2, Ui.mix(tone, 0xFFFFFFFF, 0.3f) | 0xFF000000);
            String name = Ui.fit(font, all.get(i).name, x1 - x0 - 6);
            g.drawString(font, name, (x0 + x1 - font.width(name)) / 2, bar + 2, 0xFFFFFFFF, true);
        }
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).from <= 0) continue;
            boolean on = hot.equals("" + i);
            handle(g, x(all.get(i).from), bar - 2, bar + BAR + 2, on ? Ui.gold() : 0xFFE4E8F2);
            if (on) number(g, all.get(i).from, x(all.get(i).from), bar + BAR + 5);
        }
        double start = number(doc(), "start", 50);
        int s = x(start), ink = hot.equals("start") ? Ui.gold() : 0xFFE4E8F2;
        for (int i = 0; i < 4; i++) g.fill(s - 3 + i, bar - 5 + i, s + 4 - i, bar - 4 + i, ink); // a pointer down to the bar
        String words = Plan.say("folk.start") + (hot.equals("start") ? ": " + (int) start : "");
        int w = font.width(words);
        g.drawString(font, words, Math.clamp(s - w / 2, left + 6, right - 6 - w), top + 3, ink, false);
        JsonObject o = between();
        if (o == null) return;
        int from = x(number(o, "from", 0)), to = x(number(o, "to", MOST)), y = bar + BAR + 7;
        g.fill(from, y, to, y + 2, Ui.blue());
        handle(g, from, y - 4, y + 6, hot.equals("from") ? Ui.gold() : Ui.blue());
        handle(g, to, y - 4, y + 6, hot.equals("to") ? Ui.gold() : Ui.blue());
        if (hot.equals("from") || hot.equals("to")) return;
        String when = Plan.say("folk.when");
        if (to - from > font.width(when) + 20) {
            int at = (from + to - font.width(when)) / 2;
            g.fill(at - 4, y - 4, at + font.width(when) + 4, y + 6, 0xFF1A1D28);
            g.drawString(font, when, at, y - 3, Ui.muted(), false);
        }
    }

    private static void number(GuiGraphics g, double much, int x, int y) {
        var font = Minecraft.getInstance().font;
        String s = "" + (int) much;
        g.drawString(font, s, x - font.width(s) / 2, y, Ui.gold(), false);
    }

    private static void handle(GuiGraphics g, int x, int y0, int y1, int color) {
        g.fill(x - 2, y0, x + 3, y1, 0xFF14161E);
        g.fill(x - 1, y0 + 1, x + 2, y1 - 1, color);
    }

    /** From red over sand to green. */
    private static int tone(double much) {
        return 0xFF000000 | (much < 50 ? Ui.mix(0xFFA0483C, 0xFFA08A54, (float) much / 50) : Ui.mix(0xFFA08A54, 0xFF4E8F58, (float) (much - 50) / 50));
    }
}
