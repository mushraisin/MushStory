package dev.mce.editor;

import com.google.gson.JsonObject;
import com.mojang.math.Axis;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;

/** Draws a {@link DialogueGraph} and finds what is under the mouse; all places in canvas units. */
final class GraphView {
    private static final int HEAD = 13, LINE = 10, ROW = 12, MAX_LINES = 3;
    static final int WIDTH = DialogueGraph.WIDTH;

    /** A node as drawn now. */
    record Box(int index, JsonObject node, String id, int x, int y, int h, List<String> lines, List<Dot> dots) {
        boolean inside(double cx, double cy) {
            return cx >= x && cx < x + WIDTH && cy >= y && cy < y + h;
        }
    }

    /** The end of an arrow; {@code row} is the top of its line in the box, or -1 in the head. */
    record Dot(DialogueGraph.Port port, int x, int y, int row) {}

    private final DocTree tree;
    private final DialogueGraph graph;
    private final Font font;
    final NodeWords words;
    private Map<String, Box> boxes = new HashMap<>();

    GraphView(DocTree tree, DialogueGraph graph, Font font, NodeWords.Known names) {
        this.tree = tree;
        this.graph = graph;
        this.font = font;
        this.words = new NodeWords(tree, names);
    }

    Map<String, Box> boxes() {
        return boxes;
    }

    void layout() {
        Map<String, Box> out = new java.util.LinkedHashMap<>();
        Map<String, int[]> places = graph.layout(n -> height(n, lines(n).size()));
        for (int i = 0; i < graph.nodes().size(); i++) {
            JsonObject n = graph.node(i);
            String id = DialogueGraph.text(n, "id");
            int[] at = places.get(id);
            List<String> lines = lines(n);
            int y = at[1] + HEAD + lines.size() * LINE + (lines.isEmpty() ? 0 : 4);
            List<Dot> dots = new ArrayList<>();
            for (DialogueGraph.Port p : DialogueGraph.ports(n)) {
                boolean head = p.kind() == DialogueGraph.Port.Kind.NEXT;
                dots.add(new Dot(p, at[0] + WIDTH, head ? at[1] + HEAD / 2 + 1 : y + ROW / 2, head ? -1 : y));
                if (!head) y += ROW;
            }
            out.put(id, new Box(i, n, id, at[0], at[1], height(n, lines.size()), lines, dots));
        }
        boxes = out;
    }

    private static int height(JsonObject n, int lines) {
        long rows = DialogueGraph.ports(n).stream()
                .filter(p -> p.kind() != DialogueGraph.Port.Kind.NEXT)
                .count();
        if (lines == 0 && rows == 0 && !grows(n)) return HEAD + 1;
        return HEAD + lines * LINE + (lines == 0 ? 3 : 4) + (int) rows * ROW + (grows(n) ? ROW : 0) + 1;
    }

    /** One more option or case can be added at the bottom. */
    static boolean grows(JsonObject n) {
        String type = DialogueGraph.text(n, "type");
        return type.equals("choice") || type.equals("branch");
    }

    private List<String> lines(JsonObject n) {
        String about = words.about(n);
        if (about.isEmpty()) return List.of();
        List<FormattedText> all =
                font.getSplitter().splitLines(about, WIDTH - 12, net.minecraft.network.chat.Style.EMPTY);
        List<String> out = new ArrayList<>(
                all.stream().limit(MAX_LINES).map(FormattedText::getString).toList());
        if (all.size() > MAX_LINES)
            out.set(MAX_LINES - 1, out.get(MAX_LINES - 1).stripTrailing() + "...");
        return out;
    }

    // --- drawing ---

    void render(GuiGraphics g, int selected, JsonObject row, DialogueGraph.Port dragged, double cx, double cy) {
        Set<String> reached = graph.reached();
        for (Box b : boxes.values()) {
            for (Dot d : b.dots) {
                if (dragged != null
                        && d.port.holder() == dragged.holder()
                        && d.port.key().equals(dragged.key())) {
                    arrow(g, d.x, d.y, (int) cx, (int) cy, Ui.gold());
                    continue;
                }
                Box to = boxes.get(d.port.target());
                if (to == null) {
                    g.fill(d.x, d.y, d.x + 12, d.y + 1, Ui.red());
                    g.drawString(font, "?", d.x + 14, d.y - 4, Ui.red());
                    continue;
                }
                boolean mine = b.index == selected || to.index == selected;
                arrow(g, d.x, d.y, to.x, to.y + HEAD / 2 + 1, mine ? Ui.gold() : Ui.fade(NodeWords.color(b.node), 0.6f));
            }
        }
        for (Box b : boxes.values()) box(g, b, b.index == selected, row, reached.contains(b.id), cx, cy);
    }

    private void box(GuiGraphics g, Box b, boolean picked, JsonObject row, boolean reached, double cx, double cy) {
        g.pose().pushPose();
        g.pose().translate(0, 0, picked ? 2 : 1);
        int color = NodeWords.color(b.node), x1 = b.x + WIDTH, y1 = b.y + b.h;
        Ui.panel(g, b.x, b.y, x1, y1);
        g.fill(b.x + 1, b.y + 1, x1 - 1, b.y + HEAD, Ui.fade(color, 0.28f));
        g.fill(b.x + 1, b.y + 1, b.x + 3, y1 - 1, color);
        String error = words.error(b.index);
        if (error != null) Ui.frame(g, b.x - 1, b.y - 1, x1 + 1, y1 + 1, Ui.red());
        else if (picked || b.inside(cx, cy)) Ui.frame(g, b.x, b.y, x1, y1, picked ? Ui.gold() : Ui.soft());

        String who = b.node.has("speaker") ? words.name("npc", DialogueGraph.text(b.node, "speaker")) : "";
        String title = who.isEmpty() ? NodeWords.type(b.node) : who;
        boolean named = picked || b.inside(cx, cy) || error != null; // the inner name only where one looks
        int right = named ? Math.min(60, font.width(b.id)) : 0;
        g.drawString(font, font.plainSubstrByWidth(title, WIDTH - 34 - right), b.x + 18, b.y + 3, color, false);
        boolean entry = graph.entry().equals(b.id);
        NodeWords.icon(b.node).draw(g, b.x + 6, b.y + 2, color);
        if (entry && !DialogueGraph.text(b.node, "type").equals("start"))
            Icon.START.edged(g, b.x - 5, b.y - 5, Ui.green());
        if (named) g.drawString(font, font.plainSubstrByWidth(b.id, 60), x1 - 8 - right, b.y + 3, Ui.off(), false);
        for (int i = 0; i < b.lines.size(); i++)
            g.drawString(font, b.lines.get(i), b.x + 6, b.y + HEAD + 3 + i * LINE, Ui.text(), false);
        for (Dot d : b.dots) {
            if (d.row >= 0) {
                if (row == d.port.holder() && row != b.node) g.fill(b.x + 3, d.row, x1 - 1, d.row + ROW, Ui.picked());
                else g.fill(b.x + 5, d.row, x1 - 3, d.row + 1, 0x18FFFFFF);
                g.drawString(
                        font, font.plainSubstrByWidth(words.way(d.port), WIDTH - 16), b.x + 8, d.row + 2, Ui.soft(), false);
            }
            boolean hot = Math.abs(cx - d.x) < 6 && Math.abs(cy - d.y) < 6;
            g.fill(d.x - 3, d.y - 2, d.x + 3, d.y + 3, hot ? Ui.gold() : color);
            g.fill(d.x - 2, d.y - 3, d.x + 2, d.y + 4, hot ? Ui.gold() : color);
        }
        if (grows(b.node)) Icon.PLUS.draw(g, b.x + 7, y1 - ROW, Ui.green());
        g.fill(b.x - 1, b.y + HEAD / 2 - 1, b.x + 2, b.y + HEAD / 2 + 3, color);
        if (!reached) g.fill(b.x + 1, b.y + 1, x1 - 1, y1 - 1, 0x70101218); // nobody gets here
        g.pose().popPose();
    }

    /** A bent line with a small head. */
    private static void arrow(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        arrow(g, x0, y0, x1, y1, color, false);
    }

    /** The same, {@code dashed} for a weaker tie. */
    static void arrow(GuiGraphics g, int x0, int y0, int x1, int y1, int color, boolean dashed) {
        float bend = Math.max(Math.min(24, Math.max(10, x1 - x0)), Math.abs(x1 - x0) * 0.45f);
        if (x1 < x0) bend = Math.min(90, 30 + (x0 - x1) * 0.25f);
        float px = x0, py = y0;
        int steps = Mth.clamp((Math.abs(x1 - x0) + Math.abs(y1 - y0)) / 8, 10, 40);
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps, u = 1 - t;
            float a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
            float x = a * x0 + b * (x0 + bend) + c * (x1 - bend) + d * x1, y = a * y0 + b * y0 + c * y1 + d * y1;
            g.pose().pushPose();
            g.pose().translate(px, py, 0);
            g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(y - py, x - px)));
            int length = Mth.ceil(Mth.sqrt((x - px) * (x - px) + (y - py) * (y - py)));
            if (!dashed || i % 2 == 0) g.fill(0, 0, length, 1, color);
            g.pose().popPose();
            px = x;
            py = y;
        }
        for (int i = 0; i < 4; i++) g.fill(x1 - 1 - i, y1 - i, x1 - i, y1 + i + 1, color);
    }

    // --- under the mouse ---

    Box at(double cx, double cy) {
        Box found = null;
        for (Box b : boxes.values()) if (b.inside(cx, cy)) found = b;
        return found;
    }

    Dot dot(double cx, double cy) {
        for (Box b : boxes.values())
            for (Dot d : b.dots) if (Math.abs(cx - d.x) < 6 && Math.abs(cy - d.y) < 6) return d;
        return null;
    }

    /** The option or case in this line of a box, or null. */
    static Dot rowAt(Box b, double cy) {
        for (Dot d : b.dots) if (d.row >= 0 && cy >= d.row && cy < d.row + ROW) return d;
        return null;
    }

    static boolean onPlus(Box b, double cy) {
        return grows(b.node) && cy >= b.y + b.h - ROW;
    }

    /** Shows the start of the talk, small enough to see a good part of it. */
    void home(Canvas canvas, int width) {
        GraphView.Box start = boxes().get(graph.entry());
        int far = boxes().values().stream()
                .mapToInt(b -> b.x() + GraphView.WIDTH)
                .max()
                .orElse(0);
        int x = start == null ? 0 : start.x(), y = start == null ? 0 : start.y();
        canvas.show(x, y, 20, 34, Mth.clamp((width - 40f) / Math.max(1, far - x), 0.6f, 1));
    }
}
