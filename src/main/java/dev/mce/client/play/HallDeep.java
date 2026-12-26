package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.light.StoryLights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** The dark around the glass moth: mist, light in it, pieces of what is forgotten. Painted small, then laid behind all. */
final class HallDeep {
    private static final int LINES = 240;

    private RenderTarget small;

    /**
     * @param there from a place, seen from the camera, to the screen
     * @param middle of the place, from the camera; {@code lamp} and {@code glow} from the middle
     */
    void draw(RenderTarget main, Matrix4f there, Vec3 middle, StoryLights.Stain stain, Vec3 lamp, Vec3 glow, double time) {
        ShaderInstance shader = Minecraft.getInstance().gameRenderer.getShader("mce:deep");
        if (shader == null) return;
        int dot = Math.max(1, Math.round(main.height / (float) LINES));
        int w = Math.ceilDiv(main.width, dot), h = Math.ceilDiv(main.height, dot);
        if (small == null) small = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        if (small.width != w || small.height != h) small.resize(w, h, Minecraft.ON_OSX);
        small.bindWrite(true);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        shader.setSampler("Stain", stain.texture());
        shader.setSampler("Deep", stain.texture()); // not looked at while it is painted
        shader.safeGetUniform("Pane").set(stain.pane());
        shader.safeGetUniform("There").set(there);
        shader.safeGetUniform("Back").set(new Matrix4f(there).invert());
        put(shader, "From", middle);
        put(shader, "Lamp", middle.add(lamp));
        put(shader, "Glow", middle.add(glow));
        shader.safeGetUniform("Time").set((float) (time % 3600));
        shader.safeGetUniform("Lay").set(0f);
        RenderSystem.setShader(() -> shader);
        quad();
        main.bindWrite(true);
        shader.setSampler("Deep", small.getColorTextureId());
        shader.safeGetUniform("Lay").set(1f);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        quad(); // it is as far as can be: only where nothing is
        RenderSystem.depthMask(true);
    }

    int texture() {
        return small.getColorTextureId();
    }

    private static void put(ShaderInstance shader, String name, Vec3 v) {
        shader.safeGetUniform(name).set((float) v.x, (float) v.y, (float) v.z);
    }

    private static void quad() {
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 1);
        b.addVertex(1, -1, 1);
        b.addVertex(1, 1, 1);
        b.addVertex(-1, 1, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    void close() {
        if (small != null) small.destroyBuffers();
        small = null;
    }
}
