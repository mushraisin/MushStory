package dev.mce.client.sky;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The sky, the shores and the sun in the water, and small waves on it (D213). */
final class Water {
    private static ShaderInstance shader;
    private final Copy copy = new Copy();
    private RenderTarget surface;

    static void register(RegisterShadersEvent e) {
        try {
            var id = ResourceLocation.fromNamespaceAndPath("mce", "water");
            e.registerShader(new ShaderInstance(e.getResourceProvider(), id, DefaultVertexFormat.POSITION), s -> shader = s);
        } catch (IOException x) {
            throw new IllegalStateException("The shader of water is missing", x);
        }
    }

    /** Right after the water of the game is drawn. @param deep how far everything is without it */
    void draw(RenderLevelStageEvent e, SunLight sun, DayAir air, RenderTarget deep, double drift, float time, float much) {
        // with the finest graphics of the game water is in a picture of its own until the end
        if (shader == null || deep == null || Minecraft.useShaderTransparency()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (surface == null) surface = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (surface.width != main.width || surface.height != main.height) surface.resize(main.width, main.height, Minecraft.ON_OSX);
        surface.copyDepthFrom(main);
        ShaderInstance s = shader;
        Matrix4f seen = DaySky.seen(e);
        s.safeGetUniform("Fwd").set(seen);
        s.setSampler("Picture", copy.of(main).getColorTextureId());
        s.setSampler("Surface", surface.getDepthTextureId());
        sun.place(s, e, air, deep, drift, much);
        SkyPainter.color(s, "Low", air.low());
        SkyPainter.color(s, "Middle", air.middle());
        SkyPainter.color(s, "High", air.high());
        SkyPainter.color(s, "Glow", air.glow());
        SkyPainter.color(s, "Cloud", air.cloud());
        s.safeGetUniform("Beam").set(new Vector3f(air.beam()));
        s.safeGetUniform("Time").set(time);
        var level = Minecraft.getInstance().level;
        s.safeGetUniform("Sea").set(level.getSeaLevel() - 1 + 8 / 9f);
        RenderSystem.disableBlend();
        SkyPainter.over(s);
        DaySky.done();
    }
}
