package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.MceServices;
import dev.mce.client.SkinEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * One page of a comic (D108): pictures in rows, the sides between them lean a little. The game and the window of the
 * author show the same.
 */
public final class ComicPage {
    public static final List<String> STYLES = List.of("night", "ink", "noir", "paper", "plain");
    private static final int GAP = 5, LEAN = 7, ROWS = 3, ROW = 3;
    private static final ResourceLocation SHADER = ResourceLocation.fromNamespaceAndPath("mce", "comic");

    /** One picture; the sides go from {@code x0} above to {@code low0} below. */
    public static final class Cell {
        public final int index;
        public final JsonObject o;
        public int x0, x1, low0, low1, y0, y1;
        /** From 0 to 1: its lines, its colours. */
        public float drawn = 1, filled = 1;

        Cell(int index, JsonObject o) {
            this.index = index;
            this.o = o;
        }

        int span() {
            return switch (text(o, "size", "small")) {
                case "wide" -> 2;
                case "row" -> ROW;
                case "page" -> ROW + 1;
                default -> 1;
            };
        }

        public boolean over(double x, double y) {
            if (y < y0 || y >= y1) return false;
            double k = (y - y0) / (y1 - y0);
            return x >= Mth.lerp(k, x0, low0) && x < Mth.lerp(k, x1, low1);
        }

        public int left() {
            return Math.min(x0, low0);
        }

        public int right() {
            return Math.max(x1, low1);
        }

        /** A point of the picture on the screen. */
        public double x(double part) {
            return Mth.lerp(part, left(), right());
        }

        public double y(double part) {
            return Mth.lerp(part, y0, y1);
        }

        public double partX(double x) {
            return (x - left()) / (right() - left());
        }

        public double partY(double y) {
            return (y - y0) / (y1 - y0);
        }
    }

    public final List<Cell> cells = new ArrayList<>();
    private final List<List<Cell>> rows = new ArrayList<>();
    public int left, top, right, bottom;

    static String text(JsonObject o, String key, String usual) {
        return o.has(key) ? o.get(key).getAsString() : usual;
    }

    /** What suits the windows of the story when the author has not chosen. */
    public static String style(JsonObject comic) {
        if (comic.has("style")) return comic.get("style").getAsString();
        return switch (MceServices.look().style().id()) {
            case "moth" -> "night";
            case "paper", "oak" -> "paper";
            case "nether", "deepslate" -> "noir";
            default -> "ink";
        };
    }

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(e.getResourceProvider(), SHADER, DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> {});
        } catch (IOException x) {
            // pictures are not drawn then
        }
    }

    // --- where the pictures are ---

    /** Pictures fill rows one after another; a page has as many rows as fit. */
    public static List<ComicPage> of(JsonArray panels) {
        List<ComicPage> out = new ArrayList<>();
        ComicPage page = null;
        int free = 0;
        for (int i = 0; i < panels.size(); i++) {
            Cell c = new Cell(i, panels.get(i).getAsJsonObject());
            int span = c.span();
            boolean turn = c.o.has("turn") && c.o.get("turn").getAsBoolean();
            boolean alone = page != null && page.rows.get(0).get(0).span() > ROW;
            if (page == null || turn || span > ROW || alone || span > free && page.rows.size() == ROWS) {
                out.add(page = new ComicPage());
                free = 0;
            }
            if (span > free) {
                page.rows.add(new ArrayList<>());
                free = ROW;
            }
            free -= Math.min(span, ROW);
            page.rows.get(page.rows.size() - 1).add(c);
            page.cells.add(c);
        }
        return out;
    }

    public void layout(int x0, int y0, int x1, int y1) {
        left = x0;
        top = y0;
        right = x1;
        bottom = y1;
        int n = rows.size(), tall = (y1 - y0 - GAP * (n - 1)) / n;
        for (int r = 0; r < n; r++) {
            List<Cell> row = rows.get(r);
            int all = row.stream().mapToInt(c -> Math.min(ROW, c.span())).sum(), y = y0 + r * (tall + GAP);
            double x = x0, one = (x1 - x0 - GAP * (row.size() - 1)) / (double) all;
            for (int i = 0; i < row.size(); i++) {
                Cell c = row.get(i);
                double w = one * Math.min(ROW, c.span());
                int a = i == 0 ? 0 : lean(r, i), b = i == row.size() - 1 ? 0 : lean(r, i + 1);
                c.y0 = y;
                c.y1 = r == n - 1 ? y1 : y + tall;
                c.x0 = (int) x + a;
                c.low0 = (int) x - a;
                c.x1 = (int) (x + w) + b;
                c.low1 = (int) (x + w) - b;
                x += w + GAP;
            }
        }
    }

    private static int lean(int row, int side) {
        return (row + side) % 2 == 0 ? -LEAN : LEAN;
    }

    // --- how it looks ---

    static int page(String style) {
        return switch (style) {
            case "ink" -> 0xFFF4EFE1;
            case "noir" -> 0xFF0A0A0C;
            case "paper" -> 0xFFD9C49A;
            case "plain" -> 0xFF0B0B10;
            default -> 0xFF060A16;
        };
    }

    static int line(String style) {
        return switch (style) {
            case "ink" -> 0xFF17121E;
            case "noir" -> 0xFFE8E8E8;
            case "paper" -> 0xFF4A2D1A;
            case "plain" -> 0xFFD8D8E0;
            default -> 0xFF6FA8E8;
        };
    }

    /** The sheet itself. */
    public void sheet(GuiGraphics g, String style, int around, float alpha) {
        int c = page(style) & 0xFFFFFF | (int) (alpha * 255) << 24,
                l = line(style) & 0xFFFFFF | (int) (alpha * 90) << 24;
        int x0 = left - around, y0 = top - around, x1 = right + around, y1 = bottom + around;
        g.fill(x0 + 2, y0, x1 - 2, y1, c);
        g.fill(x0, y0 + 2, x0 + 2, y1 - 2, c);
        g.fill(x1 - 2, y0 + 2, x1, y1 - 2, c);
        g.fill(x0 + 2, y0, x1 - 2, y0 + 1, l);
        g.fill(x0 + 2, y1 - 1, x1 - 2, y1, l);
        g.fill(x0, y0 + 2, x0 + 1, y1 - 2, l);
        g.fill(x1 - 1, y0 + 2, x1, y1 - 2, l);
    }

    public void draw(GuiGraphics g, String style, float alpha) {
        for (Cell c : cells) {
            picture(g, c, style, alpha);
            border(g, c, line(style), Math.min(1, c.drawn * 1.05f), alpha);
        }
    }

    private static double[] two(JsonObject o, String key, double a, double b) {
        if (!(o.get(key) instanceof JsonArray v)) return new double[] {a, b};
        return new double[] {v.get(0).getAsDouble(), v.get(1).getAsDouble()};
    }

    /** Which part of the picture is seen: its corner and how much of it, from 0 to 1. */
    static float[] part(Cell c, int w, int h) {
        double wide = (c.right() - c.left()) / (double) (c.y1 - c.y0), own = w / (double) h;
        double zoom = c.o.has("zoom") ? c.o.get("zoom").getAsDouble() : 1;
        double pw = Math.min(1, wide / own) / zoom, ph = Math.min(1, own / wide) / zoom;
        double[] s = two(c.o, "shift", 0, 0);
        return new float[] {
            (float) ((1 - pw) * (Mth.clamp(s[0], -1, 1) + 1) / 2),
            (float) ((1 - ph) * (Mth.clamp(s[1], -1, 1) + 1) / 2),
            (float) pw,
            (float) ph
        };
    }

    private static void picture(GuiGraphics g, Cell c, String style, float alpha) {
        ResourceLocation t = c.o.has("picture")
                ? NeoForge.EVENT_BUS
                        .post(new SkinEvent(c.o.get("picture").getAsString()))
                        .texture()
                : null;
        ShaderInstance s = Minecraft.getInstance().gameRenderer.getShader(SHADER.toString());
        if (t == null || s == null || c.drawn <= 0) return;
        g.flush();
        RenderSystem.setShaderTexture(0, t);
        int[] size = size(t);
        s.safeGetUniform("Size").set((float) size[0], (float) size[1]);
        s.safeGetUniform("Style").set((float) Math.max(0, STYLES.indexOf(style)));
        s.safeGetUniform("Drawn").set(c.drawn);
        s.safeGetUniform("Filled").set(c.filled);
        s.safeGetUniform("Shown").set(alpha);
        float[] p = part(c, size[0], size[1]);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> s);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int[][] at = {{c.x0, c.y0}, {c.low0, c.y1}, {c.low1, c.y1}, {c.x1, c.y0}};
        for (int[] v : at) {
            float u = (float) c.partX(v[0]), w = (float) c.partY(v[1]);
            b.addVertex(g.pose().last().pose(), v[0], v[1], 0)
                    .setUv(p[0] + u * p[2], p[1] + w * p[3])
                    .setColor(u, w, 0, 1);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static int[] size(ResourceLocation t) {
        RenderSystem.bindTexture(
                Minecraft.getInstance().getTextureManager().getTexture(t).getId());
        int w = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(3553, 0, 4096);
        int h = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(3553, 0, 4097);
        return new int[] {Math.max(1, w), Math.max(1, h)};
    }

    /** Goes round from the upper left corner as it is drawn. */
    public static void border(GuiGraphics g, Cell c, int color, float part, float alpha) {
        int col = color & 0xFFFFFF | (int) (Mth.clamp(alpha, 0, 1) * 255) << 24;
        int w = c.x1 - c.x0, h = c.y1 - c.y0, low = c.low1 - c.low0, all = w + h + low + h;
        int go = (int) (all * part);
        if (alpha < 0.02f || go <= 0) return;
        g.fill(c.x0, c.y0, c.x0 + Math.min(w, go), c.y0 + 2, col);
        go -= w;
        side(g, c.x1 - 2, c.low1 - 2, c.y0, c.y1, go, false, col);
        go -= h;
        if (go > 0) g.fill(c.low1 - Math.min(low, go), c.y1 - 2, c.low1, c.y1, col);
        go -= low;
        side(g, c.x0, c.low0, c.y0, c.y1, go, true, col);
    }

    private static void side(GuiGraphics g, int x0, int x1, int y0, int y1, int go, boolean up, int col) {
        int h = y1 - y0;
        for (int i = 0; i < Math.min(h, go); i++) {
            int y = up ? h - 1 - i : i, x = Math.round(Mth.lerp(y / (float) h, x0, x1));
            g.fill(x, y0 + y, x + 2, y0 + y + 1, col);
        }
    }
}
