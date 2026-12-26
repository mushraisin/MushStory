package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** What a code is entered with (D158). */
abstract class CodeLook {
    protected final CodeScreen of;

    CodeLook(CodeScreen of) {
        this.of = of;
    }

    static void layer(GuiGraphics g, String name, int x, int y, int w, int h) {
        piece(g, name, x, y, 0, 0, w, h, w, h);
    }

    /** A part of a picture: from u, v, so large; then the size of the whole picture. */
    static void piece(GuiGraphics g, String name, int x, int y, int u, int v, int w, int h, int wide, int high) {
        RenderSystem.enableBlend(); // what was filled before has switched it off
        var at = ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/code/" + name + ".png");
        g.blit(at, x, y, u, v, w, h, wide, high);
    }

    /** The question is a part of the picture. */
    boolean asks() {
        return false;
    }

    /** What the player is told at the lower edge. */
    abstract String hint();

    abstract void render(GuiGraphics g, double mx, double my, float time, float ticks);

    void tick() {}

    /** A sign that can be in the answer, from the keyboard. */
    abstract void type(char sign);

    void erase() {}

    /** Left, right, up or down on the keyboard. */
    void step(int dx, int dy) {}

    /** What is entered now; shorter than the answer while something is missing. */
    abstract String answer();

    void press(double mx, double my) {}

    void drag(double mx, double my) {}

    void release() {}

    void scroll(double mx, double my, int by) {}

    /** The server has answered. */
    abstract void result(boolean right);

    void close() {}
}
