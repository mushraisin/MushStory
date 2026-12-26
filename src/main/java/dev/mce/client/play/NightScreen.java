package dev.mce.client.play;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Takes keys and the mouse while a hero is chosen; the picture itself is drawn by {@link HeroesView}. */
final class NightScreen extends Screen {
    /** What the player does here. */
    interface Hands {
        void step(int by);

        void click(double x, double y);

        void take();
    }

    private final Hands hands;
    private final Consumer<Boolean> closed;
    private final boolean must;
    private boolean done;

    /** @param closed whether the player went away without a choice */
    NightScreen(Hands hands, boolean must, Consumer<Boolean> closed) {
        super(Component.translatable("mce.play.heroes"));
        this.hands = hands;
        this.must = must;
        this.closed = closed;
    }

    /** The choice is made; closing it now is not going away. */
    void done() {
        done = true;
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT -> hands.step(-1);
            case GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_TAB -> hands.step(1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_E -> hands.take();
            default -> {
                return super.keyPressed(key, scan, modifiers);
            }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) hands.click(x, y);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double wide, double by) {
        hands.step(by > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !must;
    }

    @Override
    public void removed() {
        closed.accept(!done);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
