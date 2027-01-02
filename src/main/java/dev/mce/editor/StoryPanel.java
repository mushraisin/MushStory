package dev.mce.editor;

import static dev.mce.editor.StoryScreen.SIDE;
import static dev.mce.editor.StoryScreen.TOP;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Beside the map of the story: what the picked part is, what is around it and what can come next (D137). */
final class StoryPanel {
    static final int LINE = 13;
    private static final List<String> ALONE = List.of("trigger", "npc", "dialogue", "quest", "scene", "realm", "role", "folk", "panel", "note");

    /** A line that can be clicked. */
    private record Row(int y, String kind, Runnable does) {}

    private final StoryScreen screen;
    private List<Row> rows = List.of();
    private Font font;
    private StoryGraph graph;
    private int width;

    StoryPanel(StoryScreen screen) {
        this.screen = screen;
    }

    /** Where the line that makes this kind of thing is, or -1; a lesson points at it. */
    int where(String kind) {
        return line(I18n.get("mce.editor.home.new." + kind));
    }

    /** Where the line with these words is, or -1. */
    int line(String words) {
        return rows.stream()
                .filter(r -> r.kind.equals(words))
                .mapToInt(Row::y)
                .findFirst()
                .orElse(-1);
    }

    void click(double my) {
        for (Row r : rows) {
            if (my < r.y || my >= r.y + LINE) continue;
            r.does.run();
            return;
        }
    }

    /** What can be made here: after the picked one, or by itself. */
    private int makes(GuiGraphics g, List<String> kinds, String title, int y, int mx, int my, List<Row> out) {
        int x = width - SIDE + 8;
        g.drawString(font, Component.translatable("mce.editor.map." + title), x, y, Ui.gold());
        y += LINE;
        for (String kind : kinds)
            y = line(
                    g,
                    Kinds.icon(kind),
                    I18n.get("mce.editor.home.new." + kind),
                    StoryGraph.color(kind),
                    y,
                    mx,
                    my,
                    () -> screen.add(kind),
                    out);
        return y;
    }

    private int line(
            GuiGraphics g, Icon icon, String words, int color, int y, int mx, int my, Runnable does, List<Row> out) {
        int x = width - SIDE + 8;
        if (mx >= x - 4 && mx < width - 12 && my >= y && my < y + LINE)
            g.fill(x - 4, y - 1, width - 12, y + LINE - 1, Ui.HOVER);
        icon.draw(g, x, y - 1, color);
        g.drawString(font, Ui.fit(font, words, SIDE - 40), x + 13, y + 1, Ui.text());
        out.add(new Row(y - 1, words, does));
        return y + LINE;
    }

    /** What the picked one is, what leads to it and where it leads. */
    void draw(GuiGraphics g, Font font, StoryGraph graph, String picked, int mx, int my) {
        this.font = font;
        this.graph = graph;
        width = screen.width;
        int x = width - SIDE + 8, y = TOP + 8;
        Ui.panel(g, width - SIDE, TOP, width - 8, screen.bottom());
        List<Row> out = new ArrayList<>();
        StoryGraph.Box b = graph.box(picked);
        if (b == null) {
            y = makes(g, ALONE, "make", y, mx, my, out) + 8;
            y = words(g, Component.translatable("mce.editor.map.pick"), x, y, Ui.muted());
            Component dashed = Component.translatable("mce.editor.map.dashed");
            Component lost = Component.translatable("mce.editor.map.lost_all");
            if (graph.boxes().stream().noneMatch(StoryGraph.Box::lost)) lost = Component.empty();
            // where there is little room what is wrong matters more
            int need = 10 * (font.split(dashed, SIDE - 24).size() + font.split(lost, SIDE - 24).size()) + 12;
            if (y + need < screen.bottom()) y = words(g, dashed, x, y, Ui.muted()) + 4;
            words(g, lost, x, y, Ui.red());
        } else {
            g.drawString(font, StoryGraph.kind(b.kind()), x, y, StoryGraph.color(b.kind()));
            y = words(g, Component.literal(b.label()), x, y + LINE, Ui.text());
            if (b.lost()) y = words(g, Component.translatable("mce.editor.map.lost"), x, y, Ui.red());
            if (Chain.after(b.kind()).isEmpty()) y += 6;
            else {
                y = makes(g, Chain.after(b.kind()), "next", y + 6, mx, my, out);
                if (Chain.after(b.kind()).contains("scene")) {
                    y = line(g, Icon.PLANET, I18n.get("mce.editor.map.there"), StoryGraph.color("scene"), y, mx, my, () -> screen.there(false), out);
                    y = line(g, Icon.TELEPORT, I18n.get("mce.editor.map.travel"), StoryGraph.color("scene"), y, mx, my, () -> screen.there(true), out);
                }
                if (b.kind().equals("scene"))
                    y = line(g, Icon.REACH, I18n.get("mce.editor.map.move"), Ui.soft(), y, mx, my, screen::move, out);
                y = line(g, Icon.LINK, I18n.get("mce.editor.map.tie"), Ui.soft(), y, mx, my, screen::tie, out);
            }
            y = links(g, "before", graph.before(picked), x, y + 6, mx, my, out);
            if (Chain.after("trigger").contains(b.kind())) // also from the end to the beginning
                y = line(g, Icon.PLUS, I18n.get("mce.editor.map.begin"), StoryGraph.color("trigger"), y, mx, my, screen::begin, out);
            links(g, "after", graph.after(picked), x, y + 6, mx, my, out);
        }
        rows = out;
    }

    private int words(GuiGraphics g, Component text, int x, int y, int color) {
        for (var line : font.split(text, SIDE - 24)) {
            g.drawString(font, line, x, y, color);
            y += 10;
        }
        return y + 4;
    }

    private int links(
            GuiGraphics g, String title, List<StoryGraph.Link> links, int x, int y, int mx, int my, List<Row> out) {
        g.drawString(font, Component.translatable("mce.editor.map." + title), x, y, Ui.gold());
        y += LINE;
        if (links.isEmpty()) {
            g.drawString(font, "-", x, y, Ui.off());
            return y + LINE;
        }
        for (StoryGraph.Link l : links) {
            if (y > screen.bottom() - 2 * LINE) {
                g.drawString(font, "...", x, y, Ui.off());
                return y + LINE;
            }
            StoryGraph.Box b = graph.box(title.equals("before") ? l.from() : l.to());
            y = line(
                    g,
                    Kinds.icon(b.kind()),
                    b.label(),
                    StoryGraph.color(b.kind()),
                    y,
                    mx,
                    my,
                    () -> screen.look(b.node()),
                    out);
            if (!l.through().isEmpty()) {
                String how = Component.translatable("mce.editor.map.through", l.through())
                        .getString();
                g.drawString(font, Ui.fit(font, how, SIDE - 40), x + 13, y, Ui.blue());
                y += LINE;
            }
        }
        return y;
    }
}
