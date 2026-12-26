package dev.mce.client.play;

import com.google.gson.JsonObject;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Opens the window of a riddle as soon as nothing else is open. */
final class RiddleView extends PlayView {
    private final Function<JsonObject, RiddleScreen> make;
    private RiddleScreen next, screen;

    RiddleView(Function<JsonObject, RiddleScreen> make) {
        this.make = make;
    }

    @Override
    void on(JsonObject o) {
        next = make.apply(o);
    }

    @Override
    void off(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        if (screen != null && mc.screen == screen) mc.setScreen(null);
        reset();
    }

    @Override
    void reset() {
        next = screen = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (next == null || !free) return;
        screen = next;
        next = null;
        Minecraft.getInstance().setScreen(screen);
    }
}
