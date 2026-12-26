package dev.mce.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import dev.mce.MceServices;
import dev.mce.core.Style;
import dev.mce.core.Style.Layer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Puts a part of a {@link Style} together (D92). Everything lies on whole units, the same from the middle to both sides. */
final class Layers {
    private Layers() {}

    /** @return false when the style has no such part */
    static boolean draw(GuiGraphics g, Style s, String part, int x0, int y0, int x1, int y1, float alpha) {
        List<Layer> all = s.part(part);
        for (Layer l : all) {
            int i = l.in();
            if (x1 - x0 - 2 * i <= 0 || y1 - y0 - 2 * i <= 0) continue;
            one(g, l, x0 + i, y0 + i, x1 - i, y1 - i, alpha);
        }
        return !all.isEmpty();
    }

    private static void one(GuiGraphics g, Layer l, int x0, int y0, int x1, int y1, float alpha) {
        switch (l) {
            case Layer.Fill f -> {
                int top = f.low() > 0 ? Math.max(y0, y1 - f.low()) : y0;
                g.fillGradient(x0, top, x1, y1, color(f.up(), alpha), color(f.down(), alpha));
            }
            case Layer.Tile t -> tile(g, t.of(), x0, y0, x1 - x0, y1 - y0, alpha * t.alpha());
            case Layer.Shade s -> {
                for (int i = 0; i < s.steps() && x0 + i < x1 - i && y0 + i < y1 - i; i++)
                    rim(g, x0 + i, y0 + i, x1 - i, y1 - i, 0, Ui.fade(0x57000000, alpha * (1 - i / (float) s.steps())));
            }
            case Layer.Strip s -> strip(g, s, x0, y0, x1 - x0, y1 - y0, alpha);
            case Layer.Frame f -> rim(g, x0, y0, x1, y1, 1, color(f.color(), alpha));
            case Layer.Nine n -> nine(g, n, x0, y0, x1, y1, alpha);
            case Layer.Row r -> row(g, r, x0, y0, x1, y1, alpha);
            case Layer.Pic p -> pic(g, p, x0, y0, x1, y1, alpha);
        }
    }

    private static int color(Style.Paint p, float alpha) {
        return Ui.fade(p.tone() == null ? p.color() : MceServices.look().onPanel(p.tone()), alpha);
    }

    private static void rim(GuiGraphics g, int x0, int y0, int x1, int y1, int cut, int c) {
        g.fill(x0 + cut, y0, x1 - cut, y0 + 1, c);
        g.fill(x0 + cut, y1 - 1, x1 - cut, y1, c);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, c);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, c);
    }

    private static void tint(GuiGraphics g, int c, float alpha) {
        RenderSystem.enableBlend();
        g.setColor((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f * alpha);
    }

    /** The first row of the frame that is shown now. */
    private static int frame(Style.Texture t) {
        return t.frames() == 1 ? 0 : (int) (Util.getMillis() / 50 / t.ticks() % t.frames()) * t.size();
    }

    private static void tile(GuiGraphics g, Style.Texture t, int x, int y, int w, int h, float alpha) {
        ResourceLocation file = ResourceLocation.parse(t.file());
        int n = t.size(), u = Math.floorMod(n / 2 - w / 2, n), v = Math.floorMod(n / 2 - h / 2, n), at = frame(t);
        tint(g, t.tint(), alpha);
        if (t.frames() == 1) g.blit(file, x, y, u, v, w, h, n, n);
        else
            for (int k = 0; k < h; ) { // frames lie below each other, so it cannot go on over the edge downwards
                int from = (v + k) % n, high = Math.min(n - from, h - k);
                g.blit(file, x, y + k, u, at + from, w, high, n, n * t.frames());
                k += high;
            }
        g.setColor(1, 1, 1, 1);
    }

    /** The outer edge of the texture is outside on all four sides. */
    private static void strip(GuiGraphics g, Layer.Strip s, int x, int y, int w, int h, float alpha) {
        Style.Texture t = s.of();
        ResourceLocation file = ResourceLocation.parse(t.file());
        int n = t.size(), at = frame(t) + s.from(), thick = Math.min(s.thick(), Math.min(w, h) / 2);
        tint(g, t.tint(), alpha);
        for (int side = 0; side < 4; side++) {
            int long0 = side % 2 == 0 ? w : h - 2 * thick;
            if (long0 <= 0) continue;
            g.pose().pushPose();
            switch (side) {
                case 0 -> g.pose().translate(x, y, 0);
                case 1 -> g.pose().translate(x + w, y + thick, 0);
                case 2 -> g.pose().translate(x + w, y + h, 0);
                default -> g.pose().translate(x, y + h - thick, 0);
            }
            g.pose().mulPose(Axis.ZP.rotationDegrees(side * 90));
            g.blit(file, 0, 0, Math.floorMod(n / 2 - long0 / 2, n), at, long0, thick, n, n * t.frames());
            g.pose().popPose();
        }
        g.setColor(1, 1, 1, 1);
    }

    static ResourceLocation sprite(String name) {
        return name.indexOf(':') < 0
                ? ResourceLocation.fromNamespaceAndPath("mce", "game/" + name)
                : ResourceLocation.parse(name);
    }

    static int[] size(ResourceLocation sprite) {
        var c = Minecraft.getInstance().getGuiSprites().getSprite(sprite).contents();
        return new int[] {c.width(), c.height()};
    }

    /** From where to where it goes on the screen and where that begins in the picture: {at, long, from}. */
    static List<int[]> pieces(int room, int whole, int border) {
        List<int[]> out = new ArrayList<>();
        int mid = whole - 2 * border, first = Math.min(border, (room + 1) / 2), last = Math.min(border, room / 2);
        out.add(new int[] {0, first, 0});
        if (mid > 0)
            for (int at = first; at < room - last; ) {
                int from = Math.floorMod(at - (room - mid) / 2, mid), n = Math.min(mid - from, room - last - at);
                out.add(new int[] {at, n, border + from});
                at += n;
            }
        if (last > 0) out.add(new int[] {room - last, last, whole - last});
        return out;
    }

    private static void nine(GuiGraphics g, Layer.Nine n, int x0, int y0, int x1, int y1, float alpha) {
        ResourceLocation of = sprite(n.sprite());
        int[] size = size(of);
        // a picture without a middle row keeps its height
        List<int[]> across = pieces(x1 - x0, size[0], n.border());
        List<int[]> down = size[1] > 2 * n.border()
                ? pieces(y1 - y0, size[1], n.border())
                : List.of(new int[] {0, Math.min(size[1], y1 - y0), 0});
        tint(g, -1, alpha);
        for (int i = 0; i < across.size(); i++)
            for (int k = 0; k < down.size(); k++) {
                if (n.hollow() && i > 0 && i < across.size() - 1 && k > 0 && k < down.size() - 1) continue;
                int[] a = across.get(i), d = down.get(k);
                g.blitSprite(of, size[0], size[1], a[2], d[2], x0 + a[0], y0 + d[0], a[1], d[1]);
            }
        g.setColor(1, 1, 1, 1);
    }

    private static final List<Layer> KEY = List.of(new Layer.Nine(0, "key", 3, false)),
            DOWN = List.of(new Layer.Nine(0, "key_down", 3, false));

    /** The cap of a key, the usual one when the style has none. */
    static void key(GuiGraphics g, boolean down, int x, int y, int w, float alpha) {
        String part = down ? "key_down" : "key";
        if (draw(g, MceServices.look().style(), part, x, y, x + w, y + KEY_HIGH, alpha)) return;
        for (Layer l : down ? DOWN : KEY) one(g, l, x, y, x + w, y + KEY_HIGH, alpha);
    }

    static final int KEY_HIGH = 14;

    private static void row(GuiGraphics g, Layer.Row r, int x0, int y0, int x1, int y1, float alpha) {
        ResourceLocation of = sprite(r.sprite());
        int n = size(of)[0], cx = (x0 + x1) / 2 - n / 2, cy = (y0 + y1) / 2 - n / 2;
        tint(g, -1, alpha);
        for (int k = 0; k < x1 - x0; k += r.step())
            for (int way = k == 0 ? 1 : -1; way <= 1; way += 2) {
                int x = cx + way * k, y = cy + way * k;
                if (x >= x0 + r.keep() && x + n <= x1 - r.keep()) {
                    if (k >= r.top()) g.blitSprite(of, x, y0 + r.at(), n, n);
                    g.blitSprite(of, x, y1 - r.at() - n, n, n);
                }
                if (y >= y0 + r.keep() && y + n <= y1 - r.keep()) {
                    g.blitSprite(of, x0 + r.at(), y, n, n);
                    g.blitSprite(of, x1 - r.at() - n, y, n, n);
                }
            }
        g.setColor(1, 1, 1, 1);
    }

    private static void pic(GuiGraphics g, Layer.Pic p, int x0, int y0, int x1, int y1, float alpha) {
        if (x1 - x0 + 2 * p.in() < p.least()) return;
        ResourceLocation of = p.sprite() == null ? ResourceLocation.parse(p.of().file()) : sprite(p.sprite());
        int[] size = p.sprite() == null ? new int[] {p.of().size(), p.of().size()} : size(of);
        int x = (p.x() < 0 ? x0 : p.x() > 0 ? x1 - size[0] : (x0 + x1) / 2 - size[0] / 2) + p.dx();
        int y = (p.y() < 0 ? y0 : p.y() > 0 ? y1 - size[1] : (y0 + y1) / 2 - size[1] / 2) + p.dy();
        tint(g, p.of() == null ? -1 : p.of().tint(), alpha);
        if (p.of() == null) g.blitSprite(of, x, y, size[0], size[1]);
        else g.blit(of, x, y, 0, frame(p.of()), size[0], size[1], size[0], size[1] * p.of().frames());
        g.setColor(1, 1, 1, 1);
    }
}
