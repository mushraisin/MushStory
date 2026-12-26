package dev.mce.client.play;

import com.google.gson.JsonObject;
import java.util.function.BiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;

/** Opens what the story shows about itself as soon as nothing else has the screen (D107). */
final class ReelView extends PlayView {
    private final String part;
    private final BiFunction<JsonObject, Runnable, Screen> make;
    private JsonObject waiting;
    private Screen shown;

    ReelView(String part, BiFunction<JsonObject, Runnable, Screen> make) {
        this.part = part;
        this.make = make;
    }

    @Override
    void on(JsonObject o) {
        waiting = o;
    }

    @Override
    void off(JsonObject o) {
        waiting = null;
        Minecraft mc = Minecraft.getInstance();
        if (shown != null && mc.screen == shown) mc.setScreen(null);
        shown = null;
    }

    @Override
    void reset() {
        waiting = null;
        shown = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (waiting == null || !free) return;
        JsonObject o = waiting;
        waiting = null;
        shown = make.apply(o, () -> send(part, new JsonObject()));
        Minecraft.getInstance().setScreen(shown);
    }
}
