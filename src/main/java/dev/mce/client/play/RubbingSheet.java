package dev.mce.client.play;

import dev.mce.data.model.Enums;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** A sheet of paper on the table with what charcoal has brought out (D157). */
final class RubbingSheet {
    /** With so much of the words seen the rest comes by itself, in so many ticks. */
    private static final float ENOUGH = 0.7f;

    private static final int REST = 16;

    final int width, height;
    private final Rubbing paper;
    private final Painted picture;
    private boolean dirty = true;
    private int rest = -1;
    /** Where it is and where it goes to. */
    float x, y, toX, toY;
    /** The whole sheet has been seen. */
    boolean done;

    RubbingSheet(ItemStack stack, Enums.ItemSide side, String words, int width, int height, long seed) {
        this.width = width;
        this.height = height;
        int size = Rubbing.size(width, height);
        paper = new Rubbing(
                width, height, size, ThingPicture.side(stack, side, size), room -> written(words, room), seed);
        picture = new Painted(width, height);
    }

    /** The words in the font of the game, dot by dot. */
    private static List<boolean[][]> written(String words, int room) {
        Font font = Minecraft.getInstance().font;
        List<boolean[][]> out = new ArrayList<>();
        if (words.isBlank()) return out;
        for (FormattedCharSequence row : font.split(Component.literal(words), Math.max(room, 24))) {
            out.add(Letters.row(row));
        }
        return out;
    }

    boolean over(double mx, double my) {
        return mx >= x && my >= y && mx < x + width && my < y + height;
    }

    /** Charcoal from here to there, in dots of the window. */
    void rub(double x0, double y0, double x1, double y1) {
        if (rest >= 0) return;
        paper.rub(x0 - x, y0 - y, x1 - x, y1 - y);
        dirty = true;
    }

    /** @return true when everything has just come out */
    boolean tick() {
        if (rest < 0 && !done && paper.shown() >= ENOUGH) rest = 0;
        if (rest < 0 || done) return false;
        paper.finish(++rest / (double) REST);
        dirty = true;
        done = rest >= REST;
        return done;
    }

    boolean coming() {
        return rest >= 0;
    }

    /** It slides over the table. */
    void move(float ticks) {
        float k = 1 - (float) Math.pow(0.72, ticks);
        x = Mth.lerp(k, x, toX);
        y = Mth.lerp(k, y, toY);
        if (Math.abs(x - toX) < 0.3f) x = toX;
        if (Math.abs(y - toY) < 0.3f) y = toY;
    }

    void draw(GuiGraphics g, List<FarRoom.Light> lights) {
        if (x >= g.guiWidth() || y >= g.guiHeight()) return;
        if (dirty) {
            int[] dots = new int[width * height];
            for (int i = 0; i < dots.length; i++) dots[i] = paper.color(i % width, i / width);
            picture.paint(dots);
            dirty = false;
        }
        int x0 = Math.round(x), y0 = Math.round(y);
        g.drawManaged(() -> {
            for (int k = 0; k < 6; k++)
                g.fill(x0 + 5 - k, y0 + 7 - k, x0 + width + 1 + k, y0 + height + 2 + k, 0x1C000000);
        });
        FarRoom.picture(g, picture.id(), x0, y0, x0 + width, y0 + height, lights, 1.0);
    }

    void close() {
        picture.close();
    }
}
