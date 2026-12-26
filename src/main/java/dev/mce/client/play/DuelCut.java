package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/** A blow that came through cuts the picture itself: its two halves slide apart along the cut (D161). */
final class DuelCut {
    private RenderTarget copy;

    /**
     * @param nx across the cut, {@code ny} down; the length of it is 1
     * @param slide how far each half goes along the cut, {@code gap} how far away from it
     */
    void draw(GuiGraphics g, float cx, float cy, float nx, float ny, float slide, float gap) {
        g.flush();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null || copy.width != main.width || copy.height != main.height) {
            close();
            copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        }
        int w = main.width, h = main.height;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(true);
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
        g.flush();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        Matrix4f at = g.pose().last().pose();
        for (int side = -1; side <= 1; side += 2) {
            List<float[]> half = half(g.guiWidth(), g.guiHeight(), cx, cy, nx * side, ny * side);
            if (half.size() < 3) continue;
            float dx = nx * side * gap - ny * side * slide, dy = ny * side * gap + nx * side * slide;
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);
            for (int i = 2; i < half.size(); i++)
                for (float[] p : List.of(half.get(0), half.get(i - 1), half.get(i)))
                    b.addVertex(at, p[0] + dx, p[1] + dy, 0).setUv(p[0] / g.guiWidth(), 1 - p[1] / g.guiHeight());
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        RenderSystem.enableBlend();
    }

    /** What of the screen lies on the side the arrow points to, its corners in the order of the clock against it. */
    static List<float[]> half(float w, float h, float cx, float cy, float nx, float ny) {
        float[][] all = {{0, 0}, {0, h}, {w, h}, {w, 0}};
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            float[] a = all[i], b = all[(i + 1) % 4];
            float da = (a[0] - cx) * nx + (a[1] - cy) * ny, db = (b[0] - cx) * nx + (b[1] - cy) * ny;
            if (da >= 0) out.add(a);
            if (da >= 0 != db >= 0) {
                float t = da / (da - db);
                out.add(new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
            }
        }
        return out;
    }

    void close() {
        if (copy != null) copy.destroyBuffers();
        copy = null;
    }
}
