package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;

/** A picture whose dots are counted here and sent to the video card when they have changed. */
final class Painted {
    final int width, height;
    private final DynamicTexture picture;

    Painted(int width, int height) {
        this.width = width;
        this.height = height;
        picture = new DynamicTexture(width, height, true);
    }

    /** @param dots ARGB, row by row */
    void paint(int[] dots) {
        NativeImage image = picture.getPixels();
        for (int i = 0; i < dots.length; i++) {
            int c = dots[i];
            image.setPixelRGBA(i % width, i / width, c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255);
        }
        picture.upload();
    }

    /** As it is, without any light. */
    void draw(GuiGraphics g, int x, int y) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, id());
        Matrix4f at = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(at, x, y + height, 0).setUv(0, 1);
        b.addVertex(at, x + width, y + height, 0).setUv(1, 1);
        b.addVertex(at, x + width, y, 0).setUv(1, 0);
        b.addVertex(at, x, y, 0).setUv(0, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    int id() {
        return picture.getId();
    }

    void close() {
        picture.close();
    }
}
