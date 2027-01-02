package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** A riddle in a place of blocks (D272, D273): in its own window, or beside the questions of an author who makes it. */
abstract class PlaceView<S extends BlockScene> extends PlayView {
    protected final S stage;
    private JsonObject next;
    private Screen screen;

    PlaceView(S stage) {
        this.stage = stage;
    }

    /** Only looked at by its author; comes again and again while they change it. */
    protected abstract void show(JsonObject o);

    /** The player has it before them. */
    protected abstract Screen begin(JsonObject o, LocalPlayer p);

    @Override
    void on(JsonObject o) {
        if (o.has("show")) show(o);
        else next = o;
    }

    @Override
    void off(JsonObject o) {
        if (o.has("show")) { // the riddle itself may have begun meanwhile
            if (screen == null) stage.leave();
            return;
        }
        next = null;
        if (screen != null && Minecraft.getInstance().screen == screen) screen.onClose();
        screen = null;
        stage.leave();
    }

    @Override
    void reset() {
        next = null;
        screen = null;
        stage.shut();
    }

    boolean busy() {
        return stage.busy();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (screen != null && Minecraft.getInstance().screen != screen) screen = null;
        if (next == null || !free) return;
        JsonObject o = next;
        next = null;
        Minecraft.getInstance().setScreen(screen = begin(o, p));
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
}
