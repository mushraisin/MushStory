package dev.mce.client.play;

import net.minecraft.client.gui.GuiGraphics;

/** Where a thing is looked at and how what is hidden on it comes out (D157). */
abstract class ExamineLook {
    protected final ExamineScreen of;

    ExamineLook(ExamineScreen of) {
        this.of = of;
    }

    /** @param seen the detail whose side looks at the player, or -1 */
    abstract void tick(int seen);

    abstract void render(GuiGraphics g, int mx, int my, float time);

    /** @return whether the mouse does something else here than to turn the thing */
    boolean press(double mx, double my) {
        return false;
    }

    boolean drag(double mx, double my, double dx, double dy) {
        return false;
    }

    void release() {}

    /** Without the mouse. @return false when there is nothing to do */
    boolean go() {
        return false;
    }

    void close() {}
}
