package dev.mce.client.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.data.model.Enums;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.PictureLayer;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.SceneExtras;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleFunction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Looks of the picture and the blurred background of a scene (D27, D60), drawn over the finished world. */
final class ScenePicture implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Scene");
    private static final ResourceLocation CHAIN =
            ResourceLocation.fromNamespaceAndPath("mce", "shaders/post/scene.json");

    private static final PictureLayer NONE = new PictureLayer(Enums.Look.GREY, 0, PictureLayer.WHITE);

    private PostChain chain;
    private boolean broken;
    private int width, height;

    /** @param focus distance from the camera to what stays sharp, along the view */
    void draw(List<PictureLayer> looks, Optional<SceneExtras.Blurred> blur, double focus) {
        if (broken || looks.isEmpty() && blur.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, CHAIN);
                width = 0;
            }
        } catch (IOException | RuntimeException e) {
            broken = true; // the scene plays on without it
            LOGGER.warn("Scene filters are off, the shader did not load", e);
            return;
        }
        if (width != main.width || height != main.height) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
        }
        chain.setUniform("Power", blur.map(b -> (float) b.weight()).orElse(0f));
        chain.setUniform("Focus", (float) Math.max(0.3, focus));
        chain.setUniform("Far", mc.gameRenderer.getDepthFar());
        chain.setUniform("Clock", (float) (Util.getMillis() % 600_000 / 1000.0));
        for (int i = 0; i < PictureLayer.MOST; i++) {
            PictureLayer l = i < looks.size() ? looks.get(i) : NONE;
            chain.setUniform("Look" + i, l.weight() > 0 ? l.look().ordinal() + 1 : 0);
            chain.setUniform("Amount" + i, (float) l.weight());
            chain.setUniform("Red" + i, (l.color() >> 16 & 255) / 255f);
            chain.setUniform("Green" + i, (l.color() >> 8 & 255) / 255f);
            chain.setUniform("Blue" + i, (l.color() & 255) / 255f);
        }
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(0f);
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** The picture of a scene; what the story gave the game stays under it. */
    void scene(ScenePlayback now, Pose camera, StoryPicture story, DoubleFunction<Optional<V3>> eye, float partial) {
        SceneExtras x = now.timeline.extras();
        double time = now.time(partial);
        List<PictureLayer> looks = new ArrayList<>(story.layers(partial));
        looks.addAll(x.filters(time));
        Optional<SceneExtras.Blurred> blur = x.blur(time);
        double focus = 4;
        if (camera != null && blur.isPresent())
            focus = blur.flatMap(b -> b.blur().on())
                    .or(() -> now.timeline.cameraTarget(time))
                    .flatMap(t -> now.timeline.resolver(eye).resolve(t, time))
                    .map(p -> depth(camera, p))
                    .orElse(4.0);
        draw(PictureLayer.together(looks), blur, focus);
    }

    @Override
    public void close() {
        if (chain != null) chain.close();
        chain = null;
        broken = false;
    }

    /** How far along the view of a camera a point is. */
    static double depth(Pose camera, V3 t) {
        var p = camera.pos();
        double yaw = Math.toRadians(camera.yaw()), pitch = Math.toRadians(camera.pitch());
        return (t.x() - p.x()) * Math.cos(yaw) * Math.cos(pitch)
                + (t.z() - p.z()) * Math.sin(yaw) * Math.cos(pitch)
                - (t.y() - p.y()) * Math.sin(pitch);
    }
}
