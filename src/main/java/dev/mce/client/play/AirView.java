package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** The last of the air (D84): the picture closes and the heart is heard. The bubbles are those of the game. */
final class AirView extends PlayView {
    private boolean on;
    private float want, wantWas;
    private int beat;

    @Override
    void on(JsonObject o) {
        on = true;
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        on = false;
        want = wantWas = 0;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (!on) return;
        float air = Mth.clamp(p.getAirSupply() / (float) p.getMaxAirSupply(), 0, 1);
        float to = p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) ? Mth.clamp((0.45f - air) / 0.45f, 0, 1) : 0;
        wantWas = want;
        want += (to - want) * (to > want ? 0.05f : 0.2f);
        if (want < 0.1f || --beat > 0) return;
        beat = (int) Mth.lerp(want, 26, 11);
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.8f, 0.4f + 0.6f * want));
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float w = Mth.lerp(partial, wantWas, want);
        if (w > 0.02f) Ui.edges(g, w, w * 0.92f, w * 0.7f);
    }
}
