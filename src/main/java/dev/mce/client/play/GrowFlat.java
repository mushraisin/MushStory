package dev.mce.client.play;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Skills as a window of a church or a jug, before a dark wall (D109). */
final class GrowFlat implements GrowPlace {
    private static final int WIDE = GrowPhoto.WIDE, TRAY = 52, STEP = 62;

    private final GrowLook all;
    private final GrowStage stage;
    private GlassPaint glass;
    private GrowNames names;
    private int glassX, glassY, cardX, width, height, first;
    private GrowLook.Memory held;

    GrowFlat(GrowLook all) {
        this.all = all;
        stage = new GrowStage(all.look);
    }

    @Override
    public void fit(int width, int height) {
        this.width = width;
        this.height = height;
        double size = Math.min(1, (height - TRAY - 6) / 262.0);
        GlassPaint was = glass;
        glass = new GlassPaint(new Glass(all.look, all.holds(), size), all.skills());
        if (was != null) {
            System.arraycopy(was.pieces, 0, glass.pieces, 0, was.pieces.length);
            was.close();
        }
        cardX = (int) (width * 0.64);
        int cx = (int) (width * 0.35);
        int cy = all.look.equals("jug") ? stage.standing(height) - (int) (112 * size) : (height - TRAY) / 2 + 2;
        glassX = cx - glass.glass.ox;
        glassY = cy - glass.glass.oy;
        stage.place(cx, cy, width, height, size);
        int gx = glassX, gy = glassY;
        names = new GrowNames(all, Minecraft.getInstance().font, cardX - 12, height - TRAY, new GrowNames.Around() {
            @Override
            public double[] beside(int s) {
                double[] b = glass.glass.beside(s);
                return new double[] {gx + b[0], gy + b[1], b[2]};
            }

            @Override
            public boolean taken(int x, int y) {
                return glass.glass.here(x - gx, y - gy) != Glass.OUT;
            }
        });
    }

    @Override
    public void fill(boolean once) {
        for (int s = 0; s < all.skills(); s++)
            for (int i = 0; i < all.holds(s); i++) {
                GrowLook.Memory m = all.in(s, i);
                int at = s * 3 + i;
                if (m == null) {
                    glass.put(at, null);
                    continue;
                }
                GlassPaint.Piece p = glass.pieces[at];
                if (p == null || p.of != m) {
                    p = new GlassPaint.Piece();
                    p.filled = once ? 1 : 0;
                    p.of = m;
                    p.color = all.color(m.kind);
                    p.picture = m.picture;
                }
                p.fresh = (float) m.fresh();
                glass.put(at, p);
            }
    }

    @Override
    public int cell(double x, double y) {
        return glass.glass.here((int) x - glassX, (int) y - glassY);
    }

    @Override
    public int skill(double x, double y) {
        if (y > height - TRAY) return -1;
        int s = glass.glass.skill((int) x - glassX, (int) y - glassY);
        return s >= 0 ? s : names.at(x, y);
    }

    @Override
    public int cardX() {
        return cardX;
    }

    @Override
    public int cardY() {
        return (height - TRAY) / 2;
    }

    @Override
    public boolean covers() {
        return true;
    }

    @Override
    public float draw(GuiGraphics g, Hand hand, float dt, float age) {
        float alpha = Ui.settle(Math.min(1, age / 0.6f));
        held = hand.held;
        pictures();
        glass.step(hand.skill, dt);
        double toX = glassX - 26, toY = glassY + glass.glass.h * 0.3;
        if (hand.skill >= 0) {
            double[] m = glass.glass.middle(hand.skill * 3);
            toX = glassX + m[0];
            toY = glassY + m[1] - 6;
        }
        stage.behind(g, dt, alpha, toX, toY, colours());
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        glass.draw(g, glassX, glassY, alpha);
        g.pose().translate(0, 0, 20);
        stage.before(g, alpha);
        g.pose().translate(0, 0, 10);
        for (int s = 0; s < all.skills(); s++) names.draw(g, s, s == hand.skill, alpha);
        g.pose().translate(0, 0, 30);
        tray(g, hand, alpha);
        g.pose().popPose();
        return alpha;
    }

    /** A picture of the story may come later than its piece. */
    private void pictures() {
        for (int s = 0; s < all.skills(); s++)
            for (int i = 0; i < all.holds(s); i++) {
                var m = all.in(s, i);
                var p = glass.pieces[s * 3 + i];
                if (m == null || p == null || p.picture != null || m.picture == null) continue;
                p.picture = m.picture;
                glass.put(s * 3 + i, p);
            }
    }

    /** The glass throws its colours on the wall, one light for each skill. */
    private List<FarRoom.Light> colours() {
        List<FarRoom.Light> out = new ArrayList<>();
        for (int k = 0; k < all.skills(); k++) {
            double x = 0, y = 0, red = 0, green = 0, blue = 0, much = 0;
            for (int i = k * 3; i < k * 3 + all.holds(k); i++) {
                var p = glass.pieces[i];
                if (p == null) continue;
                double[] m = glass.glass.middle(i);
                x += m[0] * p.filled;
                y += m[1] * p.filled;
                red += (p.color >> 16 & 255) / 255.0 * p.filled;
                green += (p.color >> 8 & 255) / 255.0 * p.filled;
                blue += (p.color & 255) / 255.0 * p.filled;
                much += p.filled;
            }
            if (much < 0.01) continue;
            double strong = 0.34 + 0.12 * much;
            out.add(new FarRoom.Light(
                    glassX + x / much,
                    glassY + y / much,
                    height * 0.5,
                    (float) (red * strong),
                    (float) (green * strong),
                    (float) (blue * strong)));
        }
        return out;
    }

    // --- the memories on the table ---

    private int room() {
        return Math.max(1, (width - 60) / STEP);
    }

    private int trayX(int many) {
        return (width - Math.min(many, room()) * STEP) / 2 + (STEP - WIDE) / 2;
    }

    private List<GrowLook.Memory> lying() {
        List<GrowLook.Memory> free = all.free();
        free.remove(held);
        return free;
    }

    private void tray(GuiGraphics g, Hand hand, float alpha) {
        List<GrowLook.Memory> free = lying();
        first = Mth.clamp(first, 0, Math.max(0, free.size() - room()));
        int x = trayX(free.size()), y = height - TRAY + 9;
        GrowLook.Memory over = held == null ? at(hand.x, hand.y) : null;
        for (int i = first; i < Math.min(free.size(), first + room()); i++, x += STEP)
            GrowPhoto.draw(g, all, free.get(i), x, y - (free.get(i) == over ? 3 : 0), free.get(i) == over, alpha);
        if (free.size() <= room()) return;
        var font = Minecraft.getInstance().font;
        String s = (first + 1) + " - " + (first + room()) + " / " + free.size();
        Game.words(g, font, s, width - 12 - Ui.ink(font, s), y - 9, Ui.text(Game.muted(), alpha));
    }

    @Override
    public GrowLook.Memory at(double x, double y) {
        List<GrowLook.Memory> free = lying();
        int i = (int) Math.floor((x - trayX(free.size()) + 4) / STEP);
        if (y < height - TRAY + 4 || i < 0 || i >= room() || i + first >= free.size()) return null;
        return free.get(i + first);
    }

    @Override
    public void scroll(int by) {
        first += by;
    }

    @Override
    public void close() {
        glass.close();
        all.close();
    }
}
