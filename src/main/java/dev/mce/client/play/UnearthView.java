package dev.mce.client.play;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;

/** A find is cleaned with a brush on a bench (D273). */
final class UnearthView extends PlaceView<UnearthStage> {
    UnearthView(PlayTools tools) {
        super(new UnearthStage(tools));
    }

    @Override
    protected void show(JsonObject o) {
        stage.open(o);
        stage.picked = o.has("picked") ? o.get("picked").getAsInt() : -1;
        if (o.get("clean").getAsBoolean()) stage.cover.clear();
    }

    @Override
    void render(GuiGraphics g, float partial) {
        super.render(g, partial);
        if (stage.picked >= 0) UnearthScreen.tags(g, stage, stage.seen());
    }

    @Override
    protected Screen begin(JsonObject o, LocalPlayer p) {
        stage.cover.forget(); // whoever comes again begins anew
        stage.open(o);
        stage.picked = -1;
        return new UnearthScreen(stage);
    }
}
