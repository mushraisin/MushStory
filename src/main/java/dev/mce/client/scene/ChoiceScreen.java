package dev.mce.client.scene;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Frees the mouse for a choice with a cursor (D36); the scene stays the picture. */
final class ChoiceScreen extends Screen {
    private final ScenePlayback scene;
    private final int control;
    private final AnswerCards cards;
    private final SceneControls controls;
    private double mx = Double.NaN, my;

    ChoiceScreen(AnswerCards cards, SceneControls controls) {
        super(Component.empty());
        this.scene = cards.scene;
        this.control = scene.control;
        this.cards = cards;
        this.controls = controls;
    }

    @Override
    public void tick() {
        if (scene.control != control || scene.paused || scene.closing >= 0 || !controls.plays(scene)) onClose();
    }

    @Override
    public void mouseMoved(double x, double y) {
        mx = x;
        my = y;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mouseMoved(x, y);
        int answer = cards.at(x, y);
        if (answer >= 0) controls.answer(scene, answer);
        return answer >= 0;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (code == GLFW.GLFW_KEY_ESCAPE) {
            minecraft.pauseGame(false);
            return true;
        }
        var inputs = cards.choice.inputs();
        for (int i = 0; i < inputs.size(); i++) {
            if (!scene.closed(i) && SceneControls.mapping(inputs.get(i).key()).matches(code, scan)) {
                controls.answer(scene, i);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float partial) {}

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        if (scene.control == control) cards.render(g, mx, my);
    }
}
