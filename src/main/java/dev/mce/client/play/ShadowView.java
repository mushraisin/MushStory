package dev.mce.client.play;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;

/** A thing whose shadow is a picture (D272). */
final class ShadowView extends PlaceView<ShadowStage> {
    ShadowView(PlayTools tools) {
        super(new ShadowStage(tools));
    }

    @Override
    protected void show(JsonObject o) {
        stage.open(o);
        stage.held = true;
        stage.yaw = o.get("yaw").getAsDouble();
        stage.tilt = o.get("tilt").getAsDouble();
    }

    @Override
    protected Screen begin(JsonObject o, LocalPlayer p) {
        stage.open(o);
        stage.held = false;
        stage.yaw = 38 + p.getRandom().nextInt(14);
        stage.tilt = 24;
        return new ShadowScreen(stage);
    }
}
