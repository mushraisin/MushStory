package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.runtime.net.ShopPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Shows the place where things are sold (D166) for as long as its window is open. */
final class ShopView extends PlayView {
    private final ShopStage stage;
    private final PlayTools tools;

    ShopView(PlayTools tools) {
        stage = new ShopStage(tools);
        this.tools = tools;
    }

    ShopScreen open(ShopPayloads.Shop shop, String text) {
        return new ShopScreen(shop, text.isEmpty() ? ShopTrader.title(shop.who()) : text, stage, tools.text());
    }

    /** The picture belongs to it. */
    boolean busy() {
        return stage.busy();
    }

    @Override
    void on(JsonObject o) {}

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        stage.shut();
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
