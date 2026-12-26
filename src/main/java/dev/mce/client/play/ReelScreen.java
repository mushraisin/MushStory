package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.client.ui.Covers;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** The eye goes along a wall from stop to stop (D107): memories, credits. A key or a click goes on at once. */
abstract class ReelScreen extends Screen implements Covers {

    /**
     * @param x what is looked at
     * @param begins when the eye sets out for it, in ticks
     * @param goes how long that takes
     * @param stays how long it is looked at
     */
    record Stop(double x, float begins, float goes, float stays) {
        float there() {
            return begins + goes;
        }

        float ends() {
            return begins + goes + stays;
        }
    }

    final List<Stop> stops = new ArrayList<>();
    WallStage stage;
    float time;
    private final Runnable done;
    private long last;
    private int at = -1;
    private boolean over;

    /** @param done when it was seen or left */
    ReelScreen(Component title, Runnable done) {
        super(title);
        this.done = done;
    }

    abstract void paint(GuiGraphics g, float dt, int i);

    /** The eye has set out for a stop. */
    void sets(int i) {}

    static double ease(double k) {
        double c = Mth.clamp(k, 0, 1);
        return c * c * (3 - 2 * c);
    }

    final float end() {
        return stops.get(stops.size() - 1).ends();
    }

    final double focus() {
        double x = stops.get(0).x;
        for (Stop s : stops.subList(1, stops.size())) x = Mth.lerp(ease((time - s.begins) / s.goes), x, s.x);
        return x;
    }

    /** From 0 to 1 and back while the eye is on its way. */
    final double moving(int i) {
        return i == 0 ? 0 : 1 - Math.abs(ease((time - stops.get(i).begins) / stops.get(i).goes) * 2 - 1);
    }

    final int stop() {
        int i = 0;
        while (i + 1 < stops.size() && time >= stops.get(i + 1).begins) i++;
        return i;
    }

    /** How well the words of a stop are seen. */
    final float reads(Stop s) {
        return Mth.clamp((time - s.there() + 6) / 12, 0, 1) * Mth.clamp((s.ends() - time) / 10, 0, 1);
    }

    @Override
    public final void render(GuiGraphics g, int mx, int my, float partial) {
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0.02f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        time += dt * 20;
        int i = stop();
        if (i != at) sets(at = i);
        paint(g, dt, i);
        veil(g, 1 - Mth.clamp(time / 12, 0, 1));
    }

    final void veil(GuiGraphics g, float dark) {
        if (dark > 0.004f) g.fill(0, 0, 500, width, height, Ui.fade(Tint.REEL_DARK.now(), dark));
    }

    /** Lines around the middle {@code cx}, or from it to the right. */
    final void words(GuiGraphics g, String text, int cx, int y, int most, boolean middle, int color, float alpha) {
        if (alpha < 0.03f) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        for (var row : font.split(Component.literal(text), most)) {
            Game.words(g, font, row, middle ? cx - font.width(row) / 2 : cx, y, Ui.text(color, alpha));
            y += 12;
        }
        g.pose().popPose();
    }

    /** Puts a word on the wall; its letters begin to shine one after another. */
    static void write(Relief r, boolean[][] word, int left, int high, boolean carved, float from) {
        r.put(word, left, high, carved ? -0.75f : 1);
        for (int y = 0; y < word.length; y++)
            for (int x = 0; x < word[0].length; x++)
                if (word[y][x] && r.in(left + x, high - y)) r.when[r.at(left + x, high - y)] = from + x * 0.6f;
    }

    // --- the end ---

    @Override
    public boolean covers() {
        return time < end();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) onClose();
        else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) next();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        next();
        return true;
    }

    /** The rest of this stop is left out. */
    private void next() {
        int i = stop();
        time = Math.max(time, i + 1 < stops.size() ? stops.get(i + 1).begins : end());
    }

    @Override
    public void removed() {
        if (stage != null) stage.gone();
        if (!over) done.run();
        over = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
