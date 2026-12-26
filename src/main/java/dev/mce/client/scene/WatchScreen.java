package dev.mce.client.scene;

import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * A dead player goes on watching the scene (PROMPT §9, D42): this empty window stands in for the
 * window of death until the scene is over, asks for something, or Esc is pressed.
 */
public final class WatchScreen extends Screen {
    private final Screen after;
    private final BooleanSupplier goesOn;

    private WatchScreen(Screen after, BooleanSupplier goesOn) {
        super(Component.empty());
        this.after = after;
        this.goesOn = goesOn;
    }

    public static void onOpen(ScreenEvent.Opening e, BooleanSupplier goesOn) {
        boolean leaves = e.getCurrentScreen() instanceof WatchScreen;
        if (e.getNewScreen() instanceof DeathScreen d && !leaves && goesOn.getAsBoolean())
            e.setNewScreen(new WatchScreen(d, goesOn));
    }

    /** A scene began while the window of death was open: nobody dies during a scene (SceneGuard). */
    public static void onStart(BooleanSupplier goesOn) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DeathScreen d && goesOn.getAsBoolean()) mc.setScreen(new WatchScreen(d, goesOn));
    }

    @Override
    public void tick() {
        if (!goesOn.getAsBoolean() || !minecraft.player.isDeadOrDying()) onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(minecraft.player.isDeadOrDying() ? after : null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float partial) {}
}
