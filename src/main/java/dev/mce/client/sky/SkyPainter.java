package dev.mce.client.sky;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.runtime.timeline.Heavens.Air;
import dev.mce.runtime.timeline.Heavens.Ball;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Paints the sky of a scene and the other lands in it, behind everything else (D186). */
public final class SkyPainter {
    private static ShaderInstance heaven, ball;

    private SkyPainter() {}

    public static void register(RegisterShadersEvent e) {
        try {
            var from = e.getResourceProvider();
            e.registerShader(new ShaderInstance(from, id("heaven"), DefaultVertexFormat.POSITION), s -> heaven = s);
            e.registerShader(new ShaderInstance(from, id("ball"), DefaultVertexFormat.POSITION), s -> ball = s);
            e.registerShader(new ShaderInstance(from, id("haze"), DefaultVertexFormat.POSITION), s -> SkyHaze.haze = s);
            e.registerShader(new ShaderInstance(from, id("tone"), DefaultVertexFormat.POSITION), s -> PackSky.tone = s);
        } catch (IOException x) {
            throw new IllegalStateException("Shaders of the sky are missing", x);
        }
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    /** From where it is seen: {@code look} turns the world before the eye, {@code yaw} is straight ahead in the scene. */
    public record Eye(Matrix4f look, Matrix4f lens, Vector3f from, float yaw, float time) {
        Matrix4f back() {
            return new Matrix4f(lens).mul(look).invert();
        }

        /** How large a dot of the screen is at one block away. */
        float dot() {
            return 2 / (lens.m11() * Minecraft.getInstance().getMainRenderTarget().height);
        }
    }

    /** Degrees to the right of straight ahead and up, as a way in the world. */
    public static Vector3f way(double turn, double up, float yaw) {
        float a = (float) Math.toRadians(yaw + turn), b = (float) Math.toRadians(up);
        return new Vector3f(-Mth.sin(a) * Mth.cos(b), Mth.sin(b), Mth.cos(a) * Mth.cos(b));
    }

    /** How much of the clouds of the usual sky is left beside another land. */
    private static final double USUAL_CLOUDS = 0.4;

    /**
     * @param much how strongly all of it is there: scenes in the world come and go slowly
     * @param usual the colour of the clouds of the world, for lands in the usual sky; -1 for a place without clouds
     */
    public static void draw(Eye eye, Air air, List<Ball> balls, float much, int usual) {
        if (heaven == null || ball == null) return;
        SkyStage.open();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        Matrix4f back = eye.back();
        if (air != null) {
            RenderSystem.defaultBlendFunc();
            heaven(eye, back, air, (float) air.much() * much, 0, balls);
        }
        RenderSystem.blendFunc(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
        for (Ball b : balls) ball(eye, back, b, air, much, usual);
        RenderSystem.defaultBlendFunc();
        Air clouds = balls.isEmpty() || usual < 0 ? air : clouds(air, usual);
        if (clouds != null) heaven(eye, back, clouds, (balls.isEmpty() || usual < 0 ? (float) air.much() : 1) * much, 1, balls);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        SkyStage.close();
    }

    /** The flat clouds of the world would cut through a land, so heaps in their colour go around it. */
    private static Air clouds(Air a, int usual) {
        if (a == null) return new Air(0, usual, usual, usual, 0, 0xFFFFFF, usual, 0, 0, USUAL_CLOUDS, 0);
        float k = (float) a.much();
        return new Air(
                k,
                blend(usual, a.low(), k),
                blend(usual, a.middle(), k),
                blend(usual, a.high(), k),
                blend(0, a.glow(), k),
                a.light(),
                blend(usual, a.cloud(), k),
                a.turn(),
                a.haze(),
                Mth.lerp(k, USUAL_CLOUDS, a.clouds()),
                a.stars());
    }

    /** The two nearest lands push the clouds apart. */
    private static void lands(ShaderInstance s, List<Ball> balls, float yaw) {
        int n = balls.size();
        for (int i = 0; i < 2; i++) {
            Ball b = n > i ? balls.get(n - 1 - i) : null;
            Vector3f to = b == null ? new Vector3f(0, 1, 0) : way(b.turn(), b.up(), yaw);
            s.safeGetUniform(i == 0 ? "LandA" : "LandB").set(to.x, to.y, to.z, b == null ? 0 : (float) b.wide());
        }
        color(s, "Rim", n == 0 ? 0 : balls.getLast().air());
    }

    private static void heaven(Eye eye, Matrix4f back, Air a, float much, int part, List<Ball> balls) {
        ShaderInstance s = heaven;
        s.safeGetUniform("Back").set(back);
        SkyHaze.air(s, a, eye.yaw);
        s.safeGetUniform("Eye").set(eye.from);
        s.safeGetUniform("Much").set(much);
        lands(s, balls, eye.yaw);
        s.safeGetUniform("Stars").set((float) a.stars());
        s.safeGetUniform("Time").set(eye.time);
        s.safeGetUniform("Part").set((float) part);
        over(s);
    }

    private static void ball(Eye eye, Matrix4f back, Ball b, Air air, float much, int usual) {
        LandPicture land = LandPicture.of(b.land());
        if (land == null) return;
        ShaderInstance s = ball;
        float radius = b.size() / 2f, rough = Mth.clamp(radius / 128, 0.6f, 1.6f);
        // what comes slowly may come a moment later; what is there at once has to be waited for
        AbstractTexture squares = land.squares(radius, rough, much >= 1);
        if (squares == null) return;
        Vector3f to = way(b.turn(), b.up(), eye.yaw), us = new Vector3f(to).negate();
        Vector3f right = new Vector3f(to).cross(0, 1, 0);
        if (right.lengthSquared() < 1e-4f) right.set(way(90, 0, eye.yaw));
        right.normalize();
        float sun = (float) Math.toRadians(b.sun());
        Vector3f light = new Vector3f(us)
                .mul(Mth.cos(sun))
                .add(new Vector3f(right).mul(Mth.sin(sun)))
                .add(0, 0.35f, 0)
                .normalize();
        s.safeGetUniform("Back").set(back);
        s.safeGetUniform("Core").set(new Vector3f(to).mul(radius * (1 + (float) b.gap())));
        s.safeGetUniform("Sun").set(light);
        s.safeGetUniform("Turn").set(turn(us, b));
        s.safeGetUniform("Radius").set(radius);
        s.safeGetUniform("Rough").set(rough);
        s.safeGetUniform("Crack").set((float) b.crack());
        s.safeGetUniform("Mist").set(1 - (1 - (float) b.mist()) * much);
        s.safeGetUniform("Lights").set((float) b.lights());
        s.safeGetUniform("Pixel").set(eye.dot());
        // its own clouds would hide everything once it is near
        s.safeGetUniform("Veil").set(Mth.clamp((float) b.gap() * 3 - 1.7f, 0, 1));
        // far away its blocks are smaller than a dot of the screen: two looks for each dot
        s.safeGetUniform("Fine").set(b.gap() * radius * eye.dot() > 0.33f ? 2f : 1f);
        in(s, b, air, usual, much);
        s.setSampler("Land", squares);
        s.setSampler("Strip", land.blocks);
        over(s);
    }

    /** It stands in the air of this sky: its day and its night have something of the light here, and so has its glow (D195). */
    private static void in(ShaderInstance s, Ball b, Air air, int usual, float much) {
        float tone = (float) b.tone() * much, there = air == null ? 0 : (float) air.much();
        int sky = usual < 0 ? 0xFFFFFF : usual, low = air == null ? sky : blend(sky, air.low(), there);
        int middle = air == null ? sky : blend(sky, air.middle(), there);
        color(s, "Air", blend(b.air(), low, 0.6f * tone));
        color(s, "Day", air == null ? 0xFFFFFF : blend(0xFFFFFF, air.light(), (0.55f + 0.35f * tone) * there));
        color(s, "Dark", air == null ? 0x1A2038 : blend(0x1A2038, air.middle(), 0.35f * there));
        int c = blend(middle, low, 0.45f);
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, u = (c & 255) / 255f;
        float bright = Math.max(0.05f, 0.30f * r + 0.59f * g + 0.11f * u);
        s.safeGetUniform("Tint").set(r / bright, g / bright, u / bright);
        s.safeGetUniform("Tone").set(tone);
    }

    /** The land that is chosen looks at the viewer, its axis a little to the side. */
    private static Matrix3f turn(Vector3f us, Ball b) {
        float lon = (float) Math.toRadians(b.spin() - 29.7), lat = (float) Math.toRadians(b.tilt() + 21.4);
        Vector3f place = new Vector3f(Mth.cos(lat) * Mth.cos(lon), Mth.sin(lat), Mth.cos(lat) * Mth.sin(lon));
        return base(place, 0).mul(base(us, 0.4f).transpose());
    }

    /** Three ways at right angles, the first one is {@code a}. */
    private static Matrix3f base(Vector3f a, float roll) {
        Vector3f x = (Math.abs(a.y) < 0.97f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).cross(a).normalize();
        Vector3f y = new Vector3f(a).cross(x);
        float c = Mth.cos(roll), s = Mth.sin(roll);
        return new Matrix3f(
                new Vector3f(a),
                new Vector3f(x).mul(c).add(new Vector3f(y).mul(s)),
                new Vector3f(y).mul(c).sub(new Vector3f(x).mul(s)));
    }

    private static int blend(int a, int b, float k) {
        int out = 0;
        for (int i = 0; i < 24; i += 8) out |= (int) Mth.lerp(k, a >> i & 255, b >> i & 255) << i;
        return out;
    }

    static void color(ShaderInstance s, String name, int c) {
        s.safeGetUniform(name).set((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
    }

    static void over(ShaderInstance s) {
        RenderSystem.setShader(() -> s);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
