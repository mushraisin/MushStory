package dev.mce.client.play;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.sky.PackSky;
import dev.mce.data.model.Power;
import java.io.IOException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Lays shields and rays over the finished picture of the world (D282); its depth says what stands before them. */
final class PowerPaint {
    /** A cell of a shield is so large, in square blocks. */
    private static final double CELL = 2.6;

    private static ShaderInstance dome, ray;
    private static RenderTarget deep;

    private PowerPaint() {}

    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(shader(e, "dome"), s -> dome = s);
            e.registerShader(shader(e, "ray"), s -> ray = s);
        } catch (IOException x) {
            throw new IllegalStateException("Shaders of rays and shields are missing", x);
        }
    }

    private static ShaderInstance shader(RegisterShadersEvent e, String name) throws IOException {
        return new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("mce", name), DefaultVertexFormat.POSITION);
    }

    static void draw(RenderLevelStageEvent e, Collection<SeenPower> all) {
        if (dome == null || ray == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        Matrix4f there = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()), back = new Matrix4f(there).invert();
        List<SeenPower> seen = all.stream()
                .filter(p -> p.what instanceof Power.Ray || p.what instanceof Power.Dome)
                .sorted(Comparator.comparingDouble((SeenPower p) -> -p.at.distanceToSqr(eye)))
                .toList();
        if (seen.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        boolean first = true;
        for (SeenPower p : seen) {
            AABB room = room(p, partial).move(eye.reverse());
            int[] part = part(there, room, main.width, main.height);
            if (part == null) continue;
            if (first) {
                if (deep == null) deep = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                if (deep.width != main.width || deep.height != main.height) deep.resize(main.width, main.height, Minecraft.ON_OSX);
                deep.copyDepthFrom(main);
                main.bindWrite(true);
                if (PackSky.ends()) PackSky.bind();
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ZERO, DestFactor.ONE);
                first = false;
            }
            RenderSystem.enableScissor(part[0], part[1], part[2], part[3]);
            ShaderInstance s = p.what instanceof Power.Dome ? dome : ray;
            s.setSampler("Depth", deep.getDepthTextureId());
            s.safeGetUniform("Back").set(back);
            s.safeGetUniform("Clock").set((float) (Util.getMillis() % 600_000 / 1000.0));
            PackSky.tone(s, PackSky.ends());
            if (p.what instanceof Power.Dome d) dome(s, p, d, eye, partial);
            else ray(s, p, (Power.Ray) p.what, eye, partial);
            over(s);
        }
        if (first) return;
        RenderSystem.disableScissor();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void dome(ShaderInstance s, SeenPower p, Power.Dome d, Vec3 eye, float partial) {
        Vec3 c = p.at.subtract(eye);
        float away = p.away(partial);
        s.safeGetUniform("Core").set((float) c.x, (float) c.y, (float) c.z);
        s.safeGetUniform("Radius").set((float) d.radius());
        tint(s, d.color());
        s.safeGetUniform("Come").set(p.broken ? 1 : soft(p.come(partial)) * (1 - soft(away)));
        s.safeGetUniform("Burst").set(p.broken ? away : -1f);
        s.safeGetUniform("Left").set(p.left(partial));
        s.safeGetUniform("Cells").set((float) Math.max(40, Math.round(4 * Math.PI * d.radius() * d.radius() / CELL)));
        Matrix4f[] hits = {new Matrix4f(), new Matrix4f()};
        for (int i = 0; i < 8; i++) {
            Vector4f h = new Vector4f(0, 1, 0, -1);
            if (i < p.blows.size()) {
                SeenPower.Blow b = p.blows.get(i);
                Vector3f way = b.at.subtract(p.at).normalize().scale(1 + b.hard).toVector3f();
                h.set(way, (b.age + partial) / 20);
            }
            hits[i / 4].setColumn(i % 4, h);
        }
        s.safeGetUniform("HitsA").set(hits[0]);
        s.safeGetUniform("HitsB").set(hits[1]);
    }

    private static void ray(ShaderInstance s, SeenPower p, Power.Ray r, Vec3 eye, float partial) {
        Vec3 a = p.from.subtract(eye), b = p.foot(partial).subtract(eye);
        s.safeGetUniform("From").set((float) a.x, (float) a.y, (float) a.z);
        s.safeGetUniform("Foot").set((float) b.x, (float) b.y, (float) b.z);
        s.safeGetUniform("Half").set((float) r.width() / 2);
        tint(s, r.color());
        float come = p.come(partial);
        s.safeGetUniform("Come").set(come * come);
        s.safeGetUniform("Much").set(1 - soft(p.away(partial)));
        s.safeGetUniform("Since").set(p.since(partial));
    }

    static float soft(float t) {
        return t * t * (3 - 2 * t);
    }

    private static void tint(ShaderInstance s, int c) {
        s.safeGetUniform("Tint").set((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
    }

    private static AABB room(SeenPower p, float partial) {
        if (p.what instanceof Power.Dome d) return AABB.ofSize(p.at, 2 * d.radius() + 2, 2 * d.radius() + 2, 2 * d.radius() + 2);
        double w = ((Power.Ray) p.what).width();
        Vec3 foot = p.foot(partial);
        // what runs over the ground reaches farther than the ray itself
        return new AABB(p.from, foot).inflate(w * 1.5 + 1).minmax(AABB.ofSize(foot, w * 4 + 26, 6, w * 4 + 26));
    }

    /** The part of the screen it can be seen in, null when none; all of it when it goes behind the eye. */
    private static int[] part(Matrix4f there, AABB room, int width, int height) {
        float x0 = 1, y0 = 1, x1 = -1, y1 = -1;
        int behind = 0;
        for (int i = 0; i < 8; i++) {
            Vector4f p = there.transform(new Vector4f(
                    (float) ((i & 1) == 0 ? room.minX : room.maxX), (float) ((i & 2) == 0 ? room.minY : room.maxY), (float) ((i & 4) == 0 ? room.minZ : room.maxZ), 1));
            if (p.w < 0.05f) {
                behind++;
                continue;
            }
            x0 = Math.min(x0, p.x / p.w);
            x1 = Math.max(x1, p.x / p.w);
            y0 = Math.min(y0, p.y / p.w);
            y1 = Math.max(y1, p.y / p.w);
        }
        if (behind == 8) return null;
        if (behind > 0) return new int[] {0, 0, width, height};
        int left = (int) ((Math.max(x0, -1) + 1) / 2 * width), right = (int) Math.ceil((Math.min(x1, 1) + 1) / 2 * width);
        int low = (int) ((Math.max(y0, -1) + 1) / 2 * height), top = (int) Math.ceil((Math.min(y1, 1) + 1) / 2 * height);
        return right <= left || top <= low ? null : new int[] {left, low, right - left, top - low};
    }

    private static void over(ShaderInstance s) {
        RenderSystem.setShader(() -> s);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
