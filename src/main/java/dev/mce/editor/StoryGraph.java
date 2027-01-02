package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Axis;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** One story from the server's map (D44): boxes in their places and the links between them. */
final class StoryGraph {
    static final int WIDTH = 124, HEIGHT = 27;
    static final List<String> KINDS = List.of("project", "trigger", "npc", "dialogue", "scene", "quest", "note", "realm", "role", "folk", "panel");
    private static final int COLUMN = WIDTH + 14, ROW = HEIGHT + 18;
    /** What has to be started by something; characters and places are just there. */
    private static final List<String> STARTED = List.of("dialogue", "scene", "quest", "note", "realm", "role", "folk", "panel");

    /** {@code lost}: nothing leads here. */
    record Box(String node, String kind, String id, String label, long errors, boolean lost, int x, int y) {
        boolean inside(double cx, double cy) {
            return cx >= x && cx < x + WIDTH && cy >= y && cy < y + HEIGHT;
        }
    }

    /** {@code needs}: the second only asks about the first; {@code through} are the variables. */
    record Link(String from, String to, boolean needs, String through) {}

    private final Map<String, Box> boxes = new LinkedHashMap<>();
    private final List<Link> links = new ArrayList<>();

    static List<String> stories(JsonObject answer) {
        TreeSet<String> out = new TreeSet<>();
        for (JsonElement e : answer.getAsJsonArray("nodes")) {
            String id = e.getAsJsonObject().get("id").getAsString();
            out.add(id.substring(0, id.indexOf(':')));
        }
        return List.copyOf(out);
    }

    StoryGraph(JsonObject answer, String story) {
        List<JsonObject> nodes = new ArrayList<>();
        Map<String, Integer> place = new LinkedHashMap<>();
        for (JsonElement e : answer.getAsJsonArray("nodes")) {
            JsonObject n = e.getAsJsonObject();
            if (!n.get("id").getAsString().startsWith(story + ":")) continue;
            place.put(name(n), nodes.size());
            nodes.add(n);
        }
        List<MapLayout.Arrow> arrows = new ArrayList<>();
        TreeSet<String> led = new TreeSet<>();
        for (JsonElement e : answer.getAsJsonArray("links")) {
            JsonObject l = e.getAsJsonObject();
            String from = l.get("from").getAsString(), to = l.get("to").getAsString();
            if (!place.containsKey(from) || !place.containsKey(to)) continue;
            boolean needs = l.get("needs").getAsBoolean();
            List<String> through = new ArrayList<>();
            l.getAsJsonArray("through").forEach(t -> through.add(t.getAsString().replace(story + ":", "")));
            links.add(new Link(from, to, needs, String.join(", ", through)));
            arrows.add(new MapLayout.Arrow(place.get(from), place.get(to), !needs));
            if (!needs) led.add(to);
        }
        MapLayout at = new MapLayout(nodes.size(), arrows);
        place.forEach((name, i) -> {
            JsonObject n = nodes.get(i);
            String kind = n.get("kind").getAsString(), id = n.get("id").getAsString();
            String label = n.has("label") ? n.get("label").getAsString() : "";
            if (label.isBlank()) label = DocWords.of(n);
            boolean lost = STARTED.contains(kind) && !led.contains(name) && !(n.has("alone") && n.get("alone").getAsBoolean());
            long errors = n.has("errors") ? n.get("errors").getAsLong() : 0;
            boxes.put(name, new Box(name, kind, id, label, errors, lost, at.row[i] * COLUMN, at.column[i] * ROW));
        });
    }

    private static String name(JsonObject n) {
        return n.get("kind").getAsString() + " " + n.get("id").getAsString();
    }

    java.util.Collection<Box> boxes() {
        return boxes.values();
    }

    Box box(String node) {
        return node == null ? null : boxes.get(node);
    }

    Box at(double cx, double cy) {
        for (Box b : boxes.values()) if (b.inside(cx, cy)) return b;
        return null;
    }

    List<Link> before(String node) {
        return links.stream().filter(l -> l.to.equals(node)).toList();
    }

    List<Link> after(String node) {
        return links.stream().filter(l -> l.from.equals(node)).toList();
    }

    static int color(String kind) {
        return switch (kind) {
            case "dialogue" -> Ui.blue();
            case "play" -> Ui.red();
            case "npc" -> Ui.green();
            case "quest" -> Ui.gold();
            case "realm" -> 0xFF8FB8FF;
            case "role" -> 0xFFFFC98A;
            case "folk" -> 0xFFB9D67A;
            case "panel" -> 0xFFE0A0C8;
            case "note" -> 0xFFC9A3F0;
            case "scene" -> 0xFF7FD3D0;
            case "trigger" -> 0xFFFF9D7A;
            default -> Ui.text();
        };
    }

    static Component kind(String kind) {
        return Component.translatable("mce.editor.one." + kind);
    }

    void render(GuiGraphics g, Font font, String picked, Box hot) {
        String seen = picked == null && hot != null ? hot.node : picked;
        for (Link l : links) {
            Box a = boxes.get(l.from), b = boxes.get(l.to);
            boolean mine = l.from.equals(seen) || l.to.equals(seen);
            float shown = mine ? 1 : seen != null ? 0.2f : l.needs ? 0.35f : 0.6f;
            int color = Ui.fade(mine ? Ui.gold() : l.needs ? Ui.muted() : color(a.kind), shown);
            down(g, a.x + WIDTH / 2, a.y + HEIGHT, b.x + WIDTH / 2, b.y, color, l.needs);
        }
        for (Box b : boxes.values()) {
            boolean near = seen == null
                    || b.node.equals(seen)
                    || links.stream()
                            .anyMatch(l -> l.from.equals(seen) && l.to.equals(b.node)
                                    || l.to.equals(seen) && l.from.equals(b.node));
            box(g, font, b, b.node.equals(picked), b == hot, near);
        }
    }

    /** The story goes down the screen like a text, so its arrows are those of a talk turned by a quarter. */
    private static void down(GuiGraphics g, int x0, int y0, int x1, int y1, int color, boolean dashed) {
        g.pose().pushPose();
        g.pose().mulPose(Axis.ZP.rotationDegrees(90));
        GraphView.arrow(g, y0, -x0, y1, -x1, color, dashed);
        g.pose().popPose();
    }

    private static void box(GuiGraphics g, Font font, Box b, boolean picked, boolean hot, boolean near) {
        int color = color(b.kind), x1 = b.x + WIDTH, y1 = b.y + HEIGHT;
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        Ui.panel(g, b.x, b.y, x1, y1);
        g.fill(b.x + 1, b.y + 1, b.x + 3, y1 - 1, color);
        if (b.errors > 0) Ui.frame(g, b.x - 1, b.y - 1, x1 + 1, y1 + 1, Ui.red());
        else if (picked || hot) Ui.frame(g, b.x, b.y, x1, y1, picked ? Ui.gold() : Ui.soft());
        Kinds.icon(b.kind).draw(g, b.x + 7, b.y + 4, color);
        g.drawString(font, Ui.fit(font, b.label, WIDTH - 28), b.x + 21, b.y + 5, Ui.text(), false);
        String under = b.lost
                ? Component.translatable("mce.editor.map.lost").getString()
                : kind(b.kind).getString();
        g.drawString(font, Ui.fit(font, under, WIDTH - 12), b.x + 7, b.y + 16, b.lost ? Ui.red() : Ui.off(), false);
        if (!near) g.fill(b.x + 1, b.y + 1, x1 - 1, y1 - 1, 0x90101218);
        g.pose().popPose();
    }
}
