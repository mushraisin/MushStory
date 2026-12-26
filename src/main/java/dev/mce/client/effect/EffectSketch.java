package dev.mce.client.effect;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.SkinEvent;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.EffectMath;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws the small pictures of an effect in a window of the editor (D61). */
public final class EffectSketch {
    /** How the space of the effect is seen in that window. */
    public interface View {
        /** On the screen, from forward, up, right. */
        float[] spot(V3 at);

        /** A way as it is seen: right, up, to the viewer. */
        Vector3f seen(Vector3f way);

        /** Units of the screen in one block. */
        float unit();
    }

    private EffectSketch() {}

    /** The picture of a look; null while it is on its way from the server. */
    public static ResourceLocation picture(EffectDef.Look look) {
        return look.picture().isEmpty()
                ? EffectPainter.SHAPES
                : NeoForge.EVENT_BUS
                        .post(new SkinEvent(look.picture().get().toString()))
                        .texture();
    }

    public static void draw(GuiGraphics g, View view, List<EffectMath.Dot> dots) {
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        for (boolean glow : new boolean[] {false, true}) {
            ResourceLocation now = null;
            BufferBuilder out = null;
            for (EffectMath.Dot d : dots) {
                ResourceLocation picture = d.look().glow() == glow ? picture(d.look()) : null;
                if (picture == null) continue;
                if (!picture.equals(now)) {
                    end(out, now, glow);
                    out = Tesselator.getInstance()
                            .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    now = picture;
                }
                quad(out, m, view, d);
            }
            end(out, now, glow);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void end(BufferBuilder out, ResourceLocation picture, boolean glow) {
        MeshData mesh = out == null ? null : out.build();
        if (mesh == null) return;
        if (picture == EffectPainter.SHAPES)
            Minecraft.getInstance().getTextureManager().getTexture(picture).setFilter(true, false);
        RenderSystem.setShaderTexture(0, picture);
        if (glow) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        BufferUploader.drawWithShader(mesh);
    }

    private static void quad(BufferBuilder out, Matrix4f m, View view, EffectMath.Dot d) {
        float[] uv = EffectPainter.uv(d.look(), d.frame());
        boolean flat = d.look().flat();
        float half = d.size() / 2,
                a = flat ? (float) Math.toRadians(d.turn()) : EffectPainter.angle(d, view.seen(d.way()));
        float cos = (float) Math.cos(a) * half, sin = (float) Math.sin(a) * half;
        float[][] corners = {
            {-cos + sin, -sin - cos}, {cos + sin, sin - cos}, {cos - sin, sin + cos}, {-cos - sin, -sin + cos}
        };
        for (int i = 0; i < 4; i++) {
            float x = corners[i][0], y = corners[i][1];
            float[] p;
            if (flat) p = view.spot(new V3(d.at().x() + y, d.at().y(), d.at().z() + x));
            else {
                float[] mid = view.spot(d.at());
                p = new float[] {mid[0] + x * view.unit(), mid[1] - y * view.unit()};
            }
            out.addVertex(m, p[0], p[1], 0)
                    .setUv(i == 0 || i == 3 ? uv[0] : uv[2], i < 2 ? uv[3] : uv[1])
                    .setColor(d.color());
        }
    }

    /** One shape as an icon, {@code size} wide around the middle. */
    public static void icon(GuiGraphics g, EffectDef.Look look, float cx, float cy, float size, int color) {
        ResourceLocation picture = picture(look);
        if (picture == null) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder out =
                Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float[] uv = EffectPainter.uv(look, 0);
        Matrix4f m = g.pose().last().pose();
        float h = size / 2;
        out.addVertex(m, cx - h, cy + h, 0).setUv(uv[0], uv[3]).setColor(color);
        out.addVertex(m, cx + h, cy + h, 0).setUv(uv[2], uv[3]).setColor(color);
        out.addVertex(m, cx + h, cy - h, 0).setUv(uv[2], uv[1]).setColor(color);
        out.addVertex(m, cx - h, cy - h, 0).setUv(uv[0], uv[1]).setColor(color);
        end(out, picture, false);
    }
}
