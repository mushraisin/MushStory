package dev.mce.client.play;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.mce.client.ui.Ui;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** The dark room around a radio, a phone or a mirror: a wall, a table, and only their light (D127). */
final class FarRoom {
    /** @param far as wide as it reaches; {@code color} is how bright it is too */
    record Light(double x, double y, double far, float red, float green, float blue) {
        Light dim(double much) {
            return new Light(x, y, far, (float) (red * much), (float) (green * much), (float) (blue * much));
        }
    }

    /** So many lamps the shader can count. */
    private static final int LAMPS = 16;

    private FarRoom() {}

    private static ResourceLocation block(String name) {
        return ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
    }

    private static int lit(double x, double y, List<Light> lights, double base) {
        double r = 0.035, g = 0.045, b = 0.08;
        for (Light l : lights) {
            double d = Math.hypot(x - l.x, (y - l.y) * 1.15) / l.far, much = d >= 1 ? 0 : (1 - d) * (1 - d);
            r += l.red * much;
            g += l.green * much;
            b += l.blue * much;
        }
        return 0xFF000000
                | (int) (255 * Math.min(1, r * base)) << 16
                | (int) (255 * Math.min(1, g * base)) << 8
                | (int) (255 * Math.min(1, b * base));
    }

    /** Blocks beside each other; the light on them is counted by the video card. */
    static void blocks(
            GuiGraphics g, String name, int x0, int y0, int x1, int y1, float dot, List<Light> lights, double base) {
        if (!light(g, lights, base)) return;
        RenderSystem.setShaderTexture(0, block(name));
        quad(g, x0, y0, x1, y1, (x1 - x0) / (16 * dot), (y1 - y0) / (16 * dot));
    }

    /** A picture that lies there, with the same light on it. */
    static void picture(GuiGraphics g, int id, int x0, int y0, int x1, int y1, List<Light> lights, double base) {
        if (!light(g, lights, base)) return;
        RenderSystem.setShaderTexture(0, id);
        quad(g, x0, y0, x1, y1, 1, 1);
    }

    private static boolean light(GuiGraphics g, List<Light> lights, double base) {
        ShaderInstance shader = Minecraft.getInstance().gameRenderer.getShader("mce:room");
        if (shader == null) return false;
        g.flush();
        List<Light> all = lights;
        if (all.size() > LAMPS)
            all = all.stream()
                    .sorted(Comparator.comparingDouble(l -> -l.far * (l.red + l.green + l.blue)))
                    .limit(LAMPS)
                    .toList();
        for (int k = 0; k < LAMPS / 4; k++) {
            Matrix4f where = new Matrix4f().zero(), tone = new Matrix4f().zero();
            for (int i = 0; i < 4 && k * 4 + i < all.size(); i++) {
                Light l = all.get(k * 4 + i);
                where.setColumn(i, new Vector4f((float) l.x, (float) l.y, (float) l.far, 0));
                tone.setColumn(i, new Vector4f(l.red, l.green, l.blue, 0));
            }
            shader.safeGetUniform("Where" + k).set(where);
            shader.safeGetUniform("Tone" + k).set(tone);
        }
        shader.safeGetUniform("Base").set((float) base);
        RenderSystem.setShader(() -> shader);
        return true;
    }

    private static void quad(GuiGraphics g, int x0, int y0, int x1, int y1, float u, float v) {
        RenderSystem.enableBlend();
        g.enableScissor(x0, y0, x1, y1);
        Matrix4f at = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(at, x0, y1, 0).setUv(0, v);
        b.addVertex(at, x1, y1, 0).setUv(u, v);
        b.addVertex(at, x1, y0, 0).setUv(u, 0);
        b.addVertex(at, x0, y0, 0).setUv(0, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        g.disableScissor();
    }

    /** The table from {@code top} down, seen a little from above. */
    static void table(GuiGraphics g, String name, int width, int height, int top, float dot, List<Light> lights) {
        blocks(g, name, 0, top, width, height, dot, lights, 1.5);
        g.drawManaged(() -> { // its edge is as bright as the light there
            for (int x = 0; x < width; x += 8)
                g.fill(x, top, x + 8, top + 1, lit(x + 4, top, lights, 1.6) & 0xFFFFFF | 0x90000000);
        });
        g.fillGradient(0, top - 10, width, top, 0x00000000, 0x90000000);
    }

    /** A little dust that floats where it is light. */
    static void dust(GuiGraphics g, int width, int height, Light by, float alpha) {
        g.drawManaged(() -> motes(g, width, height, by, alpha));
    }

    private static void motes(GuiGraphics g, int width, int height, Light by, float alpha) {
        double t = HeroFigure.ticks() / 20;
        for (int i = 0; i < 46; i++) {
            double x = (i * 137.5 + t * (3 + i % 5) + 14 * Math.sin(t * 0.3 + i)) % width,
                    y = height - (i * 71.3 + t * (4 + i % 7)) % height;
            double d = Math.hypot(x - by.x, y - by.y) / by.far;
            if (d >= 0.9) continue;
            int c = 0xFF000000
                    | (int) (120 + 135 * by.red) << 16
                    | (int) (120 + 135 * Math.min(1, by.green)) << 8
                    | (int) (120 + 135 * Math.min(1, by.blue));
            g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, Ui.fade(c, (float) (0.5 * (0.9 - d)) * alpha));
        }
    }

    // --- somebody far away ---

    /**
     * Whoever is at the other end, in the dark; a bad signal tears them to pieces.
     *
     * @param feet far below the window: only the upper half is seen
     * @param by the light on them, from the left
     */
    static void figure(
            GuiGraphics g,
            HeroFigure who,
            double cx,
            double feet,
            float size,
            float yaw,
            float down,
            Light by,
            double clear) {
        g.flush();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        who.put(Vec3.ZERO, 180 + yaw * 0.6f, 180 + yaw, down);
        int top = (int) (feet - size * 2.1), low = g.guiHeight();
        if (clear > 0.96) body(g, who, cx, feet, size, by, 0, 0, g.guiWidth(), low);
        else {
            int high = 5;
            long now = (long) (HeroFigure.ticks() * 0.6);
            for (int y = Math.max(0, top); y < low; y += high) {
                double torn = noise(y / high, now), much = 1 - clear;
                if (torn < much * 0.55) continue; // a strip that did not come through
                double aside = noise(y / high + 977, now) < much ? (noise(y / high + 31, now) - 0.5) * 60 * much : 0;
                body(g, who, cx + aside, feet, size, by, 0, y, g.guiWidth(), Math.min(low, y + high));
            }
        }
        RenderSystem.clear(256, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
    }

    /** Somebody who is lit from the right. */
    static void stands(GuiGraphics g, HeroFigure who, double cx, double feet, float size, float yaw, Light by) {
        g.flush();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        who.put(Vec3.ZERO, 180 + yaw, 180 + yaw, 0);
        body(g, who, cx, feet, size, by, 0.9f, 0, 0, g.guiWidth(), g.guiHeight());
        RenderSystem.clear(256, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
    }

    private static void body(
            GuiGraphics g,
            HeroFigure who,
            double cx,
            double feet,
            float size,
            Light by,
            int x0,
            int y0,
            int x1,
            int y1) {
        body(g, who, cx, feet, size, by, -0.62f, x0, y0, x1, y1);
    }

    /** @param from where the light comes from: below 0 the left */
    private static void body(
            GuiGraphics g,
            HeroFigure who,
            double cx,
            double feet,
            float size,
            Light by,
            float from,
            int x0,
            int y0,
            int x1,
            int y1) {
        var pose = g.pose();
        g.enableScissor(x0, y0, x1, y1);
        pose.pushPose();
        pose.translate(cx, feet, 70);
        pose.scale(size, size, -size * 0.5f);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        RenderSystem.setShaderLights(
                new Vector3f(from, -0.1f, 0.78f).normalize(), new Vector3f(from * 1.13f, 0.5f, 0.2f).normalize());
        RenderSystem.setShaderColor(by.red, by.green, by.blue, 1);
        var all = Minecraft.getInstance().getEntityRenderDispatcher();
        all.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> who.draw(Vec3.ZERO, pose, g.bufferSource(), LightTexture.FULL_BRIGHT));
        g.flush();
        all.setRenderShadow(true);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        pose.popPose();
        g.disableScissor();
    }

    private static double noise(long a, long b) {
        long k = a * 734287L + b * 912271L;
        k = (k ^ k >>> 13) * 1274126177L;
        return ((k ^ k >>> 16) & 1023) / 1023.0;
    }

    /** What is in the air when nobody is heard; it thins out where somebody comes through. */
    static void noise(GuiGraphics g, double cx, double cy, double rx, double ry, float dot, double clear, int color) {
        g.drawManaged(() -> grains(g, cx, cy, rx, ry, dot, clear, color));
    }

    private static void grains(
            GuiGraphics g, double cx, double cy, double rx, double ry, float dot, double clear, int color) {
        double much = 0.34 * (1 - clear);
        if (much < 0.01) return;
        int size = Math.max(1, Math.round(dot * 2));
        long now = (long) (HeroFigure.ticks() * 0.7);
        for (int y = (int) (cy - ry); y < cy + ry; y += size)
            for (int x = (int) (cx - rx); x < cx + rx; x += size) {
                double d = Math.hypot((x - cx) / rx, (y - cy) / ry);
                if (d >= 1) continue;
                double n = noise(x * 31L + y * 17977L, now);
                if (n > much * (1.1 - d)) continue;
                float bright = (float) (0.15 + 0.6 * noise(y * 7L + x * 911L, now + 5));
                g.fill(
                        x,
                        y,
                        x + size,
                        y + size,
                        Ui.fade(n < 0.06 ? 0xFF000000 : color, bright * (float) Mth.clamp(1.4 - d, 0, 1)));
            }
    }
}
