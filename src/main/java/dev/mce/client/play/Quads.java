package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** Many pieces of one picture laid in one go: a picture that sways or breaks is cut into rows (D160). */
final class Quads {
    private final BufferBuilder out =
            Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    private final Matrix4f at;
    private final float wide, high;
    /** What everything is multiplied with, 0 to 1. */
    float alpha = 1;

    /** @param name under {@code textures/gui/}, {@code wide} and {@code high} are of the whole picture */
    Quads(GuiGraphics g, String name, int wide, int high) {
        g.flush();
        this.wide = wide;
        this.high = high;
        at = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/" + name + ".png"));
    }

    void add(float x, float y, float w, float h, float u, float v, int color, float much) {
        if (w <= 0 || h <= 0 || much * alpha <= 0.004f) return;
        int c = Math.round(255 * Math.min(1, alpha * Math.min(1, much))) << 24 | color & 0xFFFFFF;
        float u0 = u / wide, u1 = (u + w) / wide, v0 = v / high, v1 = (v + h) / high;
        out.addVertex(at, x, y, 0).setUv(u0, v0).setColor(c);
        out.addVertex(at, x, y + h, 0).setUv(u0, v1).setColor(c);
        out.addVertex(at, x + w, y + h, 0).setUv(u1, v1).setColor(c);
        out.addVertex(at, x + w, y, 0).setUv(u1, v0).setColor(c);
    }

    /** @param big how many dots of the screen's picture one of its own makes */
    void scaled(float x, float y, float w, float h, float u, float v, int big) {
        int c = Math.round(255 * Math.min(1, alpha)) << 24 | 0xFFFFFF;
        float u0 = u / wide, u1 = (u + w) / wide, v0 = v / high, v1 = (v + h) / high;
        out.addVertex(at, x, y, 0).setUv(u0, v0).setColor(c);
        out.addVertex(at, x, y + h * big, 0).setUv(u0, v1).setColor(c);
        out.addVertex(at, x + w * big, y + h * big, 0).setUv(u1, v1).setColor(c);
        out.addVertex(at, x + w * big, y, 0).setUv(u1, v0).setColor(c);
    }

    /** A piece of the picture laid over more or less room than it has. */
    void stretched(float x, float y, float w, float h, float u, float v, float pw, float ph) {
        if (w <= 0 || h <= 0) return;
        int c = Math.round(255 * Math.min(1, alpha)) << 24 | 0xFFFFFF;
        float u0 = u / wide, u1 = (u + pw) / wide, v0 = v / high, v1 = (v + ph) / high;
        out.addVertex(at, x, y, 0).setUv(u0, v0).setColor(c);
        out.addVertex(at, x, y + h, 0).setUv(u0, v1).setColor(c);
        out.addVertex(at, x + w, y + h, 0).setUv(u1, v1).setColor(c);
        out.addVertex(at, x + w, y, 0).setUv(u1, v0).setColor(c);
    }

    /** The same seen in a mirror. */
    void flipped(float x, float y, float w, float h, float u, float v) {
        int c = Math.round(255 * Math.min(1, alpha)) << 24 | 0xFFFFFF;
        float u0 = (u + w) / wide, u1 = u / wide, v0 = v / high, v1 = (v + h) / high;
        out.addVertex(at, x, y, 0).setUv(u0, v0).setColor(c);
        out.addVertex(at, x, y + h, 0).setUv(u0, v1).setColor(c);
        out.addVertex(at, x + w, y + h, 0).setUv(u1, v1).setColor(c);
        out.addVertex(at, x + w, y, 0).setUv(u1, v0).setColor(c);
    }

    void add(float x, float y, float w, float h, float u, float v) {
        add(x, y, w, h, u, v, 0xFFFFFF, 1);
    }

    void end() {
        var all = out.build();
        if (all != null) BufferUploader.drawWithShader(all);
    }
}
