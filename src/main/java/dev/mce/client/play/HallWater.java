package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.light.StoryLights;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Still water on the floor of a place (D141): it gives back the picture, and rings go over it. */
final class HallWater {
    private static final int RINGS = 4;

    private static final class Ring {
        double x, z, age, strong;
    }

    private final Deque<Ring> rings = new ArrayDeque<>();
    /** From the floor. */
    final double high;

    private double clock;
    private RenderTarget mirror;

    HallWater(double high) {
        this.high = high;
    }

    /** Something touches the water there, counted from the middle of the place. */
    void touch(double x, double z, double strong) {
        Ring r = new Ring();
        r.x = x;
        r.z = z;
        r.strong = strong;
        rings.addLast(r);
        if (rings.size() > RINGS) rings.removeFirst();
    }

    void step(float dt) {
        clock += dt;
        rings.forEach(r -> r.age += dt);
        rings.removeIf(r -> r.age > 5);
    }

    /**
     * What the water gives back of something that is no part of the picture yet.
     *
     * @param middle of the place, from the camera
     * @param how draws it, with the look it is given
     */
    void mirror(RenderTarget main, Matrix4f see, Vec3 middle, Consumer<Matrix4f> how) {
        int w = main.width / 2, h = main.height / 2;
        if (mirror == null) mirror = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        if (mirror.width != w || mirror.height != h) mirror.resize(w, h, Minecraft.ON_OSX);
        mirror.setClearColor(0, 0, 0, 0);
        mirror.clear(Minecraft.ON_OSX);
        mirror.bindWrite(true);
        float level = (float) (middle.y + high);
        RenderSystem.disableCull(); // what is mirrored is turned inside out
        how.accept(new Matrix4f(see).translate(0, 2 * level, 0).scale(1, -1, 1));
        RenderSystem.enableCull();
        main.bindWrite(true);
    }

    void close() {
        if (mirror != null) mirror.destroyBuffers();
        mirror = null;
    }

    /**
     * @param lit the picture as it is now
     * @param middle of the place, from the camera
     * @param stain the glass that throws its colours on the water; {@code lamp} is before it, from the middle
     * @param deep the picture of the dark behind everything
     */
    void draw(RenderTarget lit, Matrix4f there, Vec3 middle, StoryLights.Stain stain, Vec3 lamp, int deep) {
        var shader = Minecraft.getInstance().gameRenderer.getShader("mce:pool");
        if (shader == null) return;
        shader.setSampler("Picture", lit.getColorTextureId());
        shader.setSampler("Depth", lit.getDepthTextureId());
        shader.setSampler("Mirror", mirror.getColorTextureId());
        shader.safeGetUniform("There").set(there);
        shader.safeGetUniform("Back").set(new Matrix4f(there).invert());
        shader.safeGetUniform("From").set((float) middle.x, (float) middle.y, (float) middle.z);
        shader.safeGetUniform("Time").set((float) (clock % 600));
        shader.safeGetUniform("Shown").set(1f);
        shader.setSampler("Stain", stain.texture());
        shader.setSampler("Deep", deep);
        shader.safeGetUniform("Pane").set(stain.pane());
        Vec3 from = middle.add(lamp);
        shader.safeGetUniform("Lamp").set((float) from.x, (float) from.y, (float) from.z);
        int i = 0;
        for (Ring r : rings)
            shader.safeGetUniform("Ring" + i++).set((float) r.x, (float) r.z, (float) r.age, (float) r.strong);
        while (i < RINGS) shader.safeGetUniform("Ring" + i++).set(0f, 0f, 0f, 0f);
        RenderSystem.setShader(() -> shader);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        float y = (float) (middle.y + high), x = (float) middle.x, z = (float) middle.z;
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(x - 30, y, z - 34);
        b.addVertex(x - 30, y, z + 5);
        b.addVertex(x + 30, y, z + 5);
        b.addVertex(x + 30, y, z - 34);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
    }
}
