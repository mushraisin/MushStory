package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.SkyEvent;
import dev.mce.runtime.timeline.Heavens.Air;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** The air of a scene over the world: what stands far away goes over into the sky that is behind it (D193). */
public final class SkyHaze {
    static ShaderInstance haze;
    /** How far away everything is: all of it, and only what is solid. */
    private static final RenderTarget[] DEEP = new RenderTarget[2];

    private SkyHaze() {}

    /**
     * @param seen the world before the eye, with the lens
     * @param on binds the picture it is laid on
     * @param pack whether a shader pack has lit the world: it does not ask the game for the light of a sky
     * @param before only what one sees through, the rest has it already
     */
    static void draw(Matrix4f seen, Runnable on, boolean pack, boolean before) {
        if (haze == null) return;
        SkyEvent.Haze a = NeoForge.EVENT_BUS.post(new SkyEvent.Haze());
        Minecraft mc = Minecraft.getInstance();
        if (a.air == null || a.much <= 0 || blind(mc)) return;
        deep(mc, before ? 1 : 0);
        on.run();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        ShaderInstance s = haze;
        s.setSampler("Depth", DEEP[before ? 1 : 0].getDepthTextureId());
        s.setSampler("Solid", DEEP[0].getDepthTextureId());
        s.safeGetUniform("Back").set(new Matrix4f(seen).invert());
        s.safeGetUniform("Before").set(before ? 1f : 0f);
        air(s, a.air, a.yaw);
        SkyPainter.color(s, "Light", a.air.light());
        s.safeGetUniform("Far").set(Math.min(mc.gameRenderer.getRenderDistance(), (float) a.air.haze()));
        PackSky.tone(s, pack && PackSky.on());
        if (pack) {
            s.safeGetUniform("Part").set(0f);
            s.safeGetUniform("Much").set(a.much * (before ? 0.4f : 0.8f));
            RenderSystem.blendFuncSeparate(SourceFactor.DST_COLOR, DestFactor.ZERO, SourceFactor.ZERO, DestFactor.ONE);
            SkyPainter.over(s);
        }
        s.safeGetUniform("Part").set(1f);
        s.safeGetUniform("Much").set(a.much);
        RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE); // what shines by itself keeps its mark
        SkyPainter.over(s);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
    }

    /** The colours that the sky and the haze have in common. */
    static void air(ShaderInstance s, Air a, float yaw) {
        SkyPainter.color(s, "Low", a.low());
        SkyPainter.color(s, "Middle", a.middle());
        SkyPainter.color(s, "High", a.high());
        SkyPainter.color(s, "Glow", a.glow());
        SkyPainter.color(s, "Cloud", a.cloud());
        s.safeGetUniform("GlowAt").set(SkyPainter.way(a.turn(), 3, yaw));
        s.safeGetUniform("Clouds").set((float) a.clouds());
    }

    /** Under water and with bad eyes there is another haze, and it is thicker. */
    private static boolean blind(Minecraft mc) {
        return mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE
                || mc.player != null
                        && (mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS));
    }

    private static void deep(Minecraft mc, int i) {
        RenderTarget main = mc.getMainRenderTarget();
        if (DEEP[i] == null) DEEP[i] = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (DEEP[i].width != main.width || DEEP[i].height != main.height)
            DEEP[i].resize(main.width, main.height, Minecraft.ON_OSX);
        DEEP[i].copyDepthFrom(main);
        DEEP[i].bindWrite(false);
    }
}
