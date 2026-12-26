package dev.mce.client.play;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** What is around a window or a jug (D109): a wall behind it, a table, and a small moth that gives light. */
final class GrowStage {
    private final String look;
    private int x, width, height;
    /** Where the small moth is. */
    private double flyX, flyY;

    private boolean right = true;

    GrowStage(String look) {
        this.look = look;
    }

    /** @param x, y the middle of the glass */
    void place(int x, int y, int width, int height, double size) {
        this.x = x;
        this.width = width;
        this.height = height;
        if (flyX != 0) return;
        flyX = x - 150 * size;
        flyY = y - 60 * size;
    }

    /**
     * @param toX, toY where the small moth would like to be
     * @param colours the light that comes through the glass
     */
    void behind(GuiGraphics g, float dt, float alpha, double toX, double toY, List<FarRoom.Light> colours) {
        double t = HeroFigure.ticks(), k = 1 - Math.exp(-dt * 3), dx = (toX - flyX) * k;
        if (Math.abs(dx) > 0.3) right = dx > 0;
        flyX += dx;
        flyY += (toY + Math.sin(t / 8) * 3 - flyY) * k;
        double breath = 0.9 + 0.1 * Math.sin(t / 14);
        g.fill(0, 0, width, height, 0xFF03050C);
        List<FarRoom.Light> all = new ArrayList<>(colours);
        all.add(new FarRoom.Light(flyX, flyY, height * 1.15, 0.16f, 0.32f, 0.72f).dim(breath));
        int top = table();
        all.addFirst(
                new FarRoom.Light(width * 0.5, height, width * 0.55, 0.3f, 0.27f, 0.26f)); // what lies there is seen
        FarRoom.blocks(g, "deepslate_bricks", 0, 0, width, top, 1.5f, all, 1.25);
        FarRoom.table(g, "dark_oak_planks", width, height, top, 1.5f, all);
        FarLook.glow(g, (int) flyX, (int) flyY, (int) (height * 0.4), 0xFF4C84DC, alpha * 0.3f * (float) breath);
        FarRoom.dust(g, width, height, all.getLast(), alpha);
        if (look.equals("jug")) FarLook.glow(g, x, top + 4, 76, 0xFF000000, alpha * 0.9f);
    }

    /** Where the foot of the jug is. */
    int standing(int height) {
        return height - 58;
    }

    /** Where the table begins; the pictures lie on it, and the jug stands. */
    int table() {
        return height - (look.equals("jug") ? 70 : 52);
    }

    /** The small moth is before the glass. */
    void before(GuiGraphics g, float alpha) {
        MothPicture.draw(g, flyX, flyY, right, alpha, 34);
    }
}
