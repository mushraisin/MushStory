package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** Bubbles, boxes and large sounds of a comic (D108), drawn dot by dot. */
public final class ComicWords {
    private static final int PAD = 6, BIG = 3;

    /** How one style draws them. */
    private record Tone(int fill, int line, int words, int box, int boxWords, int boom, int boomLine) {}

    private ComicWords() {}

    private static Tone tone(String style) {
        return switch (style) {
            case "ink" -> new Tone(0xFFFFFFFF, 0xFF17121E, 0xFF17121E, 0xFFFFE08A, 0xFF17121E, 0xFFFFC933, 0xFF17121E);
            case "noir" -> new Tone(0xFFF4F4F4, 0xFF08080A, 0xFF08080A, 0xFF08080A, 0xFFF4F4F4, 0xFFF4F4F4, 0xFF08080A);
            case "paper" ->
                new Tone(0xFFF6E9C6, 0xFF4A2D1A, 0xFF3A2010, 0xFFC9A66A, 0xFF2E1A0C, 0xFFA8341E, 0xFFF6E9C6);
            case "plain" ->
                new Tone(0xF0101018, 0xFFD8D8E0, 0xFFFFFFFF, 0xF0101018, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF101018);
            default -> new Tone(0xFF0A1530, 0xFF9CCBFF, 0xFFF2F8FF, 0xFF060A16, 0xFFB9D6F6, 0xFFFFC46B, 0xFF0A1024);
        };
    }

    /**
     * Where words are on the screen.
     *
     * @param tx, ty where the tail points
     */
    public record Spot(int x0, int y0, int x1, int y1, int tx, int ty, List<FormattedCharSequence> rows) {
        public boolean over(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }

        public boolean tip(double x, double y) {
            return Math.hypot(x - tx, y - ty) < 6;
        }
    }

    public static String kind(JsonObject w) {
        return ComicPage.text(w, "kind", "say");
    }

    /** Whether a tail belongs to it. */
    public static boolean tail(JsonObject w) {
        return kind(w).matches("say|think|shout");
    }

    private static double at(JsonObject w, String key, int i, double usual) {
        return w.get(key) instanceof JsonArray a ? a.get(i).getAsDouble() : usual;
    }

    /** @param n which one of its picture, so that several without a place do not lie on each other */
    public static Spot spot(ComicPage page, ComicPage.Cell c, JsonObject w, String text, int n) {
        Font font = Minecraft.getInstance().font;
        String kind = kind(w);
        boolean boom = kind.equals("boom"), box = kind.equals("box");
        int most = Mth.clamp((c.right() - c.left()) * (box ? 80 : 62) / 100, 70, 220);
        var rows = font.split(Component.literal(text), boom ? 10000 : most);
        int wide = rows.stream().mapToInt(font::width).max().orElse(8), tall = rows.size() * 10 - 2;
        int bw = boom ? wide * BIG + 8 : wide + PAD * 2, bh = boom ? tall * BIG + 10 : tall + PAD * 2 - 1;
        double cx = c.x(at(w, "at", 0, box ? 0 : n % 2 == 0 ? 0.36 : 0.66)),
                cy = c.y(at(w, "at", 1, box ? 0 : 0.16 + 0.26 * n));
        int x0 = Mth.clamp(
                (int) cx - bw / 2,
                Math.max(page.left, c.left() + (box ? 4 : -8)),
                Math.max(page.left, Math.min(page.right, c.right() + 8) - bw));
        int y0 = Mth.clamp((int) cy - bh / 2, c.y0 + (box ? 4 : -4), Math.max(c.y0, c.y1 + 4 - bh));
        int tx = (int) c.x(at(w, "to", 0, 0.5)), ty = (int) c.y(at(w, "to", 1, 0.55));
        return new Spot(x0, y0, x0 + bw, y0 + bh, tx, ty, rows);
    }

    /** @param grown from 0 to 1 as it comes */
    public static void draw(GuiGraphics g, JsonObject w, Spot s, String style, float grown, float alpha) {
        if (grown <= 0 || alpha < 0.03f) return;
        Tone t = tone(style);
        String kind = kind(w);
        g.pose().pushPose();
        g.pose().translate(0, 0, 20);
        if (kind.equals("boom")) {
            boom(g, s, t, grown, alpha);
            g.pose().popPose();
            return;
        }
        int cy = (s.y0 + s.y1) / 2, half = Math.max(3, Math.round((s.y1 - s.y0) / 2f * Math.min(1, grown * 1.6f)));
        int cx = (s.x0 + s.x1) / 2, side = Math.max(4, Math.round((s.x1 - s.x0) / 2f * Math.min(1, grown * 1.6f)));
        int x0 = cx - side, x1 = cx + side, y0 = cy - half, y1 = cy + half;
        int fill = Ui.fade(kind.equals("box") ? t.box : t.fill, alpha), line = Ui.fade(t.line, alpha);
        if (kind.equals("box")) {
            g.fill(x0, y0, x1, y1, line);
            g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
        } else {
            boolean shout = kind.equals("shout"), think = kind.equals("think");
            if (!think) tailOf(g, cx, cy, s, 2, line);
            else puffs(g, cx, cy, s, fill, line);
            round(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, think ? 6 : 4, line);
            if (shout) teeth(g, x0, y0, x1, y1, 1, line);
            round(g, x0, y0, x1, y1, think ? 6 : 4, fill);
            if (shout) teeth(g, x0, y0, x1, y1, 0, fill);
            if (!think) tailOf(g, cx, cy, s, 0, fill);
        }
        float words = Mth.clamp(grown * 2.5f - 1.5f, 0, 1) * alpha;
        if (words > 0.03f) {
            Font font = Minecraft.getInstance().font;
            int y = s.y0 + PAD, c = Ui.text(kind.equals("box") ? t.boxWords : t.words, words);
            for (var row : s.rows) {
                g.drawString(font, row, (s.x0 + s.x1 - font.width(row) + 1) / 2, y, c, false);
                y += 10;
            }
        }
        g.pose().popPose();
    }

    private static void round(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int c) {
        int[] in = r > 4 ? new int[] {6, 4, 3, 2, 1, 1} : new int[] {4, 2, 1, 1};
        r = Math.min(in.length, (y1 - y0) / 2);
        g.fill(x0, y0 + r, x1, y1 - r, c);
        for (int i = 0; i < r; i++) {
            g.fill(x0 + in[i], y0 + i, x1 - in[i], y0 + i + 1, c);
            g.fill(x0 + in[i], y1 - i - 1, x1 - in[i], y1 - i, c);
        }
    }

    /** Teeth all around, the same on both sides of the middle. */
    private static void teeth(GuiGraphics g, int x0, int y0, int x1, int y1, int more, int c) {
        int n = Math.max(2, (x1 - x0 - 8) / 14);
        for (int i = 0; i < n; i++) {
            int cx = Math.round(x0 + 4 + (x1 - x0 - 8) * (i + 0.5f) / n), tall = i % 2 == 0 ? 8 : 5;
            for (int k = 0; k < tall + more; k++) {
                int half = (tall + more - k + 1) / 2 + more;
                g.fill(cx - half, y0 - k - 1, cx + half, y0 - k, c);
                g.fill(cx - half, y1 + k, cx + half, y1 + k + 1, c);
            }
        }
        int m = Math.max(1, (y1 - y0 - 6) / 10);
        for (int i = 0; i < m; i++) {
            int cy = Math.round(y0 + 3 + (y1 - y0 - 6) * (i + 0.5f) / m);
            for (int k = 0; k < 5 + more; k++) {
                int half = (5 + more - k + 1) / 2 + more;
                g.fill(x0 - k - 1, cy - half, x0 - k, cy + half, c);
                g.fill(x1 + k, cy - half, x1 + k + 1, cy + half, c);
            }
        }
    }

    /** A wedge from the bubble to the one who speaks. */
    private static void tailOf(GuiGraphics g, int cx, int cy, Spot s, int more, int c) {
        if (s.over(s.tx, s.ty)) return;
        double dx = s.tx - cx, dy = s.ty - cy;
        boolean down = Math.abs(dy) * (s.x1 - s.x0) > Math.abs(dx) * (s.y1 - s.y0);
        // begins at the side it leaves, not in the middle of the words
        double sx = Mth.clamp(cx + dx * 0.35, s.x0 + 9, Math.max(s.x0 + 9, s.x1 - 9)),
                sy = Mth.clamp(cy + dy * 0.35, s.y0 + 6, Math.max(s.y0 + 6, s.y1 - 6));
        if (down) sy = dy > 0 ? s.y1 - 2 : s.y0 + 2;
        else sx = dx > 0 ? s.x1 - 2 : s.x0 + 2;
        int n = (int) Math.max(1, Math.abs(down ? s.ty - sy : s.tx - sx));
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n, wide = 4.5 * (1 - k) + (more > 0 ? 1.2 : 0);
            if (more == 0 && i == n) break;
            int x = (int) Math.round(Mth.lerp(k, sx, s.tx)),
                    y = (int) Math.round(Mth.lerp(k, sy, s.ty)),
                    h = (int) Math.round(wide);
            if (down) g.fill(x - h, y, x + Math.max(1, h), y + 1, c);
            else g.fill(x, y - h, x + 1, y + Math.max(1, h), c);
        }
    }

    private static void puffs(GuiGraphics g, int cx, int cy, Spot s, int fill, int line) {
        double ex = Mth.clamp(s.tx, s.x0 + 8, Math.max(s.x0 + 8, s.x1 - 8)), ey = s.ty > cy ? s.y1 + 2 : s.y0 - 2;
        int[] sizes = {4, 3, 2};
        for (int i = 0; i < 3; i++) {
            double k = (i + 0.6) / 3.0;
            int x = (int) Mth.lerp(k, ex, s.tx), y = (int) Mth.lerp(k, ey, s.ty), r = sizes[i];
            dot(g, x, y, r + 1, line);
            dot(g, x, y, r, fill);
        }
    }

    private static void dot(GuiGraphics g, int x, int y, int r, int c) {
        for (int i = -r; i < r; i++) {
            int half = (int) Math.round(Math.sqrt(r * r - (i + 0.5) * (i + 0.5)));
            g.fill(x - half, y + i, x + half, y + i + 1, c);
        }
    }

    /** Large letters, every second one a step higher; they come larger than they stay. */
    private static void boom(GuiGraphics g, Spot s, Tone t, float grown, float alpha) {
        Font font = Minecraft.getInstance().font;
        int k = grown < 0.35f ? BIG + 1 : BIG;
        float a = alpha * Math.min(1, grown * 4);
        for (int pass = 0; pass < 2; pass++) {
            int y = (s.y0 + s.y1) / 2 - s.rows.size() * 10 * k / 2 + k;
            for (var row : s.rows) {
                StringBuilder all = new StringBuilder();
                row.accept((i, style, code) -> {
                    all.appendCodePoint(code);
                    return true;
                });
                int x = (s.x0 + s.x1) / 2 - font.width(row) * k / 2;
                for (int i = 0; i < all.length(); i++) {
                    String one = all.substring(i, i + 1);
                    int up = i % 2 == 0 ? 0 : -k;
                    if (pass == 0)
                        for (int dx = -1; dx <= 1; dx++)
                            for (int dy = -1; dy <= 1; dy++)
                                letter(g, font, one, x + dx * 3, y + up + dy * 3, k, t.boomLine, a);
                    else letter(g, font, one, x, y + up, k, t.boom, a);
                    x += font.width(one) * k;
                }
                y += 10 * k;
            }
        }
    }

    private static void letter(GuiGraphics g, Font font, String s, int x, int y, int k, int c, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, s, 0, 0, Ui.text(c, alpha), false);
        g.pose().popPose();
    }
}
