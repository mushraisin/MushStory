package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** An open bag as {@code tools/make_bags.py} paints it: rim, lining, lid with straps, and the dark in it (D102). */
final class BagBoard {
    static final int CELL = 20;
    /** So wide is the rim around the cells, and so far the lid stands above it. */
    static final int RIM = 14, LID = 22;

    private static final int PIECE = 48, CORNER = 16, LID_WIDE = 72, LID_HIGH = 26, LID_END = 26, STRAP = 38;
    private static final int DARK = 256, HOLE = 400;
    private static final Map<String, ResourceLocation> FILES = new HashMap<>();

    final String look;
    /** The first cell, and how many there are. */
    int x, y;

    final int wide, high;

    BagBoard(String look, int wide, int high) {
        this.look = look;
        this.wide = wide;
        this.high = high;
    }

    /** Pockets of the style that is worn. */
    static BagBoard pockets(int wide, int high) {
        String s = dev.mce.MceServices.look().style().id(), own = "pockets_" + s;
        boolean has = net.minecraft.client.Minecraft.getInstance()
                .getResourceManager()
                .getResource(file("rim_" + own))
                .isPresent();
        return new BagBoard(has ? own : "pockets", wide, high);
    }

    private static ResourceLocation file(String name) {
        return FILES.computeIfAbsent(
                name, n -> ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/bag/" + n + ".png"));
    }

    boolean lid() {
        return !look.startsWith("pockets") && !look.equals("chest");
    }

    int width() {
        return wide * CELL + 2 * RIM;
    }

    int height() {
        return high * CELL + 2 * RIM + (lid() ? LID : 0);
    }

    boolean over(double mx, double my) {
        return mx >= x && my >= y && mx < x + wide * CELL && my < y + high * CELL;
    }

    /** Also the rim: what is let go there does not fall to the ground. */
    boolean near(double mx, double my) {
        return mx >= x - RIM && my >= y - RIM && mx < x + wide * CELL + RIM && my < y + high * CELL + RIM;
    }

    /** @param open how far the lid is thrown back, 0 to 1 */
    void draw(GuiGraphics g, float open) {
        RenderSystem.enableBlend();
        int x0 = x - RIM, y0 = y - RIM, x1 = x + wide * CELL + RIM, y1 = y + high * CELL + RIM;
        if (lid()) {
            int up = Math.round((LID_HIGH - 5) * open), w = x1 - x0 - 8;
            ResourceLocation f = file("flap_" + look);
            int seen = Math.min(LID_HIGH, up + 5);
            for (int i = 0; i < w; ) {
                int u = i < LID_END
                        ? i
                        : w - i <= LID_END ? LID_WIDE - (w - i) : LID_END + (i - LID_END) % (LID_WIDE - 2 * LID_END);
                int n = i < LID_END
                        ? LID_END - i
                        : w - i <= LID_END ? w - i : Math.min(w - LID_END - i, LID_WIDE - LID_END - u);
                g.blit(f, x0 + 4 + i, y0 - up, u, 0, n, seen, LID_WIDE, LID_HIGH);
                i += n;
            }
        }
        ResourceLocation floor = file("floor_" + look);
        for (int a = 0; a < wide; a++)
            for (int b = 0; b < high; b++) g.blit(floor, x + a * CELL, y + b * CELL, 0, 0, CELL, CELL, CELL, CELL);
        rim(g, file("rim_" + look), x0, y0, x1, y1);
        if (!lid()) return;
        int up = Math.round((LID_HIGH - 5) * open) + 6, quarter = (x1 - x0) / 4;
        for (int at : new int[] {x0 + quarter - 5, x1 - quarter - 6})
            g.blit(file("strap_" + look), at, y0 - up, 0, 0, 11, STRAP, 11, STRAP);
    }

    private static void rim(GuiGraphics g, ResourceLocation t, int x0, int y0, int x1, int y1) {
        int far = PIECE - CORNER, middle = PIECE - 2 * CORNER;
        for (int sx = 0; sx < 2; sx++)
            for (int sy = 0; sy < 2; sy++)
                g.blit(
                        t,
                        sx == 0 ? x0 : x1 - CORNER,
                        sy == 0 ? y0 : y1 - CORNER,
                        sx * far,
                        sy * far,
                        CORNER,
                        CORNER,
                        PIECE,
                        PIECE);
        for (int i = x0 + CORNER; i < x1 - CORNER; i += middle) {
            int n = Math.min(middle, x1 - CORNER - i);
            g.blit(t, i, y0, CORNER, 0, n, CORNER, PIECE, PIECE);
            g.blit(t, i, y1 - CORNER, CORNER, far, n, CORNER, PIECE, PIECE);
        }
        for (int i = y0 + CORNER; i < y1 - CORNER; i += middle) {
            int n = Math.min(middle, y1 - CORNER - i);
            g.blit(t, x0, i, 0, CORNER, CORNER, n, PIECE, PIECE);
            g.blit(t, x1 - CORNER, i, far, CORNER, CORNER, n, PIECE, PIECE);
        }
    }

    /**
     * It is dark in the bag but for the light at the pointer.
     *
     * @param scale of the pose, as what is cut off does not know of it
     */
    void dark(GuiGraphics g, float lx, float ly, float much, float scale) {
        int x0 = x - 1, y0 = y - 1, x1 = x + wide * CELL + 1, y1 = y + high * CELL + 1;
        g.enableScissor((int) (x0 * scale), (int) (y0 * scale), Math.round(x1 * scale), Math.round(y1 * scale));
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(0, 0, 210); // above the things
        g.setColor(1, 1, 1, much);
        int hx = Math.round(lx) - HOLE / 2, hy = Math.round(ly) - HOLE / 2;
        g.blit(file("shade"), hx, hy, HOLE, HOLE, 0, 0, DARK, DARK, DARK, DARK);
        g.setColor(1, 1, 1, 1);
        int c = (int) (212 * much) << 24 | 0x08060E;
        g.fill(x0, y0, x1, Math.max(y0, Math.min(y1, hy)), c);
        g.fill(x0, Math.min(y1, Math.max(y0, hy + HOLE)), x1, y1, c);
        int top = Math.max(y0, hy), low = Math.min(y1, hy + HOLE);
        if (low > top) {
            g.fill(x0, top, Math.max(x0, Math.min(x1, hx)), low, c);
            g.fill(Math.min(x1, Math.max(x0, hx + HOLE)), top, x1, low, c);
        }
        g.flush();
        g.pose().popPose();
        g.disableScissor();
    }
}
