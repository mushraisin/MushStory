package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The choice of a world at a gate or in a story (D233). */
final class RealmsView extends PlayView {
    private final PlayTools tools;
    private final RealmStage stage;
    private JsonObject now;
    private RealmScreen screen;

    RealmsView(PlayTools tools) {
        this.tools = tools;
        stage = new RealmStage(tools);
    }

    @Override
    void on(JsonObject o) {
        if (now != null) { // what has come before the window is open is kept
            JsonArray both = now.getAsJsonArray("isles").deepCopy();
            both.addAll(o.getAsJsonArray("isles"));
            o.add("isles", both);
        }
        if (screen != null) stage.news(o.getAsJsonArray("list"), o.getAsJsonArray("isles"));
        else now = o;
    }

    @Override
    void off(JsonObject o) {
        now = null;
        if (screen != null) screen.onClose();
        screen = null;
    }

    @Override
    void reset() {
        now = null;
        screen = null;
        stage.shut();
    }

    boolean busy() {
        return stage.busy();
    }

    @Override
    void placed(CameraPlacedEvent e) {
        stage.step();
        stage.camera(e);
    }

    @Override
    boolean instead() {
        return stage.on();
    }

    @Override
    void world(RenderLevelStageEvent e) {
        stage.render(e);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        stage.fov(e);
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        stage.fog(e);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        stage.veil(g);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (screen != null && Minecraft.getInstance().screen != screen) screen = null;
        if (now == null || !free) return;
        stage.open(now.getAsJsonArray("list"), now.getAsJsonArray("isles"));
        screen = new RealmScreen(stage, now.has("title") ? now.get("title").getAsString() : "", tools.text()::apply);
        now = null;
        Minecraft.getInstance().setScreen(screen);
    }
}
