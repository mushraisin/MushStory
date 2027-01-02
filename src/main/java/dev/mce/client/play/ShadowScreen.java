package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The hands at the thing of {@link ShadowStage} (D272). */
final class ShadowScreen extends Screen {
    private final ShadowStage stage;
    private boolean said;
    private int age;

    ShadowScreen(ShadowStage stage) {
        super(Component.translatable("mce.riddle.shadow"));
        this.stage = stage;
    }

    @Override
    public void tick() {
        age++;
        stage.tick();
        if (stage.over()) onClose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        stage.held = true;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        stage.held = false;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        stage.turn(dx * 0.55, dy * 0.4);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        double step = 3;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> stage.turn(-step, 0);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> stage.turn(step, 0);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> stage.turn(0, -step);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> stage.turn(0, step);
            case GLFW.GLFW_KEY_E -> onClose();
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public void onClose() {
        send();
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        send();
        stage.held = false;
        stage.leave();
    }

    private void send() {
        if (said) return;
        said = true;
        JsonObject o = new JsonObject();
        o.addProperty("end", stage.whole() ? "SOLVED" : "LEFT");
        PlayView.send("shadow", o);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        stage.mouse((float) (mx * 2.0 / width - 1), (float) (my * 2.0 / height - 1));
        float seen = stage.seen() * Math.clamp((age - 10) / 20f, 0, 1) * (stage.whole() ? 0 : 1);
        if (seen > 0.05f) Ui.centered(g, font, I18n.get("mce.riddle.shadow.how"), width / 2f, height - 20, Ui.fade(0xFF000000 | Game.calm(), seen));
    }
}
