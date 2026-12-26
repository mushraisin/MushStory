package dev.mce.client.play;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** The names of the skills around the glass, each beside its part (D129). */
final class GrowNames {
    /** What stands on the screen already. */
    interface Around {
        /** Where the name of a skill can begin; the third number is the way out: -1 left, 1 right. */
        double[] beside(int skill);

        boolean taken(int x, int y);
    }

    private final GrowLook all;
    private final Font font;
    private final int right, bottom;
    private final Around around;
    /** Where each stands: x, y, how wide. */
    private final int[][] at;

    GrowNames(GrowLook all, Font font, int right, int bottom, Around around) {
        this.all = all;
        this.font = font;
        this.right = right;
        this.bottom = bottom;
        this.around = around;
        at = new int[all.skills()][];
        for (int i = 0; i < at.length; i++) at[i] = beside(i);
    }

    private String called(int s) {
        return all.text(all.skill(s).get("name").getAsString());
    }

    /** Beside its part, but never over the glass, another name or the table. */
    private int[] beside(int s) {
        double[] by = around.beside(s);
        int w = Math.max(Ui.ink(font, called(s)), all.holds(s) * 7), way = by[2] < 0 ? -1 : 1;
        int y = Mth.clamp((int) Math.round(by[1]) - 6, 5, bottom - 20);
        int x = (int) Math.round(by[0] - (way < 0 ? w : 0));
        while (x > 6 && x < right - w && !free(x, y, w, s)) x += way;
        for (int i = 0; i < 6 && !free(x, y, w, s); i++) y += y < bottom / 2 ? 20 : -20;
        return new int[] {Mth.clamp(x, 6, right - w), y, w};
    }

    private boolean free(int x, int y, int w, int before) {
        for (int i = 0; i < before; i++)
            if (x < at[i][0] + at[i][2] + 6 && at[i][0] < x + w + 6 && Math.abs(y - at[i][1]) < 19) return false;
        for (int dy = -2; dy < 17; dy += 3)
            for (int dx = -5; dx < w + 5; dx += 3) if (around.taken(x + dx, y + dy)) return false;
        return true;
    }

    private double dx, dy;

    /** The glass has moved from where the names were given their places; they go along by whole dots of the screen. */
    void follow(double x, double y) {
        double dot = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        dx = Math.round(x * dot) / dot;
        dy = Math.round(y * dot) / dot;
    }

    /** The skill whose name is there, or -1. */
    int at(double mx, double my) {
        double x = mx - dx, y = my - dy;
        for (int i = 0; i < at.length; i++)
            if (x >= at[i][0] - 3 && x < at[i][0] + at[i][2] + 3 && y >= at[i][1] - 2 && y < at[i][1] + 17) return i;
        return -1;
    }

    void draw(GuiGraphics g, int s, boolean lit, float alpha) {
        int x = at[s][0], y = at[s][1];
        g.pose().pushPose();
        g.pose().translate(dx, dy, 0);
        Game.words(g, font, called(s), x, y, Ui.text(lit ? 0xFFFFFFFF : 0xFFC2D2F2, alpha));
        for (int i = 0; i < all.holds(s); i++) GrowCard.pip(g, all, all.kindIn(s, i), x + i * 7, y + 10, 5, alpha);
        g.pose().popPose();
    }
}
