package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Enums;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Going over between two places built alike (D90): the picture closes like a portal and opens on the other side. */
final class TwinView extends PlayView {

    private final PlayTools tools;
    private final KeyMapping key;
    private final KeyHints hints;
    private boolean on, closing;
    private String look;
    private float shut, shutWas, no;

    TwinView(PlayTools tools, KeyMapping key, KeyHints hints) {
        this.tools = tools;
        this.key = key;
        this.hints = hints;
    }

    @Override
    void on(JsonObject o) {
        if (o.has("no")) {
            no = 1;
            MceSounds.play(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.7f, 0.5f);
            return;
        }
        boolean uses = !o.has("key") || o.get("key").getAsBoolean();
        if (!on && uses) hints.show(key, "mce.play.twin");
        on = true;
        look = o.has("look") ? o.get("look").getAsString() : null;
        closing = o.get("going").getAsBoolean();
        if (closing) MceSounds.play("twin", 1, 0.8f);
        boolean there = o.get("there").getAsBoolean();
        Enums.Look l = null;
        for (Enums.Look x : Enums.Look.values()) if (there && x.id.equals(look)) l = x;
        if (!closing) tools.picture().hold("twin", l, 1, 6);
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        if (on) tools.picture().hold("twin", null, 1, 10);
        on = closing = false;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        shutWas = shut;
        shut = Mth.clamp(shut + (closing ? 0.17f : -0.09f), 0, 1);
        no = Math.max(0, no - 0.08f);
        while (key.consumeClick()) if (on && free && !closing) send("twin", new JsonObject());
    }

    private float shut(float partial) {
        float s = Mth.lerp(partial, shutWas, shut);
        return s * s * (3 - 2 * s);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        e.setFOV(e.getFOV() * (1 + 0.45 * shut((float) e.getPartialTick())));
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float s = shut(partial);
        if (no > 0) Ui.edges(g, no * 0.6f, no * 0.5f, no * 0.1f);
        if (s < 0.01f) return;
        int w = g.guiWidth(), h = g.guiHeight();
        TextureAtlasSprite portal = Minecraft.getInstance()
                .getBlockRenderer()
                .getBlockModelShaper()
                .getParticleIcon(Blocks.NETHER_PORTAL.defaultBlockState());
        RenderSystem.enableBlend();
        boolean past = "sepia".equals(look) || "old_film".equals(look);
        float r = past ? 1 : 0.85f, b = past ? 0.55f : 1;
        g.setColor(r, past ? 0.8f : 0.7f, b, Math.min(1, s * 1.25f));
        int size = Math.max(w, h) / 3;
        for (int y = 0; y < h; y += size) for (int x = 0; x < w; x += size) g.blit(x, y, 0, size, size, portal);
        g.setColor(1, 1, 1, 1);
        float white = Mth.clamp((s - 0.6f) / 0.4f, 0, 1);
        g.fill(0, 0, w, h, Ui.fade(0xFF000000 | (past ? Tint.TWIN_GOLD.now() : Tint.TWIN_PURPLE.now()), white));
    }
}
