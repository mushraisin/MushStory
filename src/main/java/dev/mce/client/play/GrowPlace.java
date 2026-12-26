package dev.mce.client.play;

import net.minecraft.client.gui.GuiGraphics;

/** Where the player puts memories into skills (D141): what is seen there and what is under the mouse. */
interface GrowPlace {
    /** What the mouse does. */
    final class Hand {
        GrowLook.Memory held;
        double x, y;
        /** The skill under it, or -1. */
        int skill = -1;
    }

    /** The window has another size. */
    void fit(int width, int height);

    /** The memories go into the panes where the server has them; {@code once}: they have been there already. */
    void fill(boolean once);

    /** The pane under the mouse as in {@link Glass#here}. */
    int cell(double x, double y);

    /** The skill whose part or name is there, or -1. */
    int skill(double x, double y);

    /** The memory in no skill that lies there, or null. */
    GrowLook.Memory at(double x, double y);

    /** @return how much the words may be seen, 0 to 1 */
    float draw(GuiGraphics g, Hand hand, float dt, float age);

    /** Nothing of the world is seen behind it, and it does not need the world either. */
    default boolean covers() {
        return false;
    }

    /** Where the words about a skill begin, and what is their middle. */
    int cardX();

    int cardY();

    void scroll(int by);

    /** What the player holds, its middle at the mouse. */
    default void held(GuiGraphics g, GrowLook.Memory m, float x, float y, float alpha) {}

    /** Whether {@link #held} draws it; else it is the photo of the memory. */
    default boolean holds() {
        return false;
    }

    void close();
}
