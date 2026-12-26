package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.client.sky.OwnPaint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Chase;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * What is behind the player takes the picture from its edges (D162): rocks, fire or a darkness that looks back. The
 * pictures: tools/make_chase.py.
 */
public final class ChaseFrame {
    private static final int WIDE = 640, HIGH = 360, EYE_W = 15, EYE_H = 11, LIDS = 4;
    /** Where eyes open in the dark: x, y, how near it must be, how large (printed by make_chase.py). */
    private static final float[][] EYES = {
        {539, 237, 0.311f, 1}, {587, 100, 0.216f, 1}, {536, 291, 0.257f, 2}, {200, 291, 0.326f, 2},
        {601, 196, 0.145f, 1}, {60, 138, 0.238f, 1}, {195, 45, 0.27f, 2}, {110, 291, 0.31f, 2},
        {349, 291, 0.3f, 1}, {526, 37, 0.179f, 2}, {319, 27, 0.203f, 1}
    };

    private static ShaderInstance shader, smoke;

    /** Something small that flies over the picture: a spark or a crumb of stone. */
    private static final class Bit {
        float x, y, wasX, wasY, vx, vy;
        int age, life, size, color;
    }

    private final Random random = new Random();
    private final List<Bit> bits = new ArrayList<>();
    private final int[] seen = new int[EYES.length];
    private int age;

    public static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "chase"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> shader = s);
            e.registerShader(
                    new ShaderInstance(
                            e.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("mce", "billow"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> smoke = s);
        } catch (IOException x) {
            shader = smoke = null; // then the picture stays as it is
        }
    }

    /** For clouds that end dot by dot instead of fading. */
    static void billows(Runnable draw) {
        OwnPaint.draw(smoke, () -> {
            RenderSystem.setShader(() -> smoke);
            draw.run();
        });
    }

    public void reset() {
        bits.clear();
        java.util.Arrays.fill(seen, 0);
    }

    /** @param cover how much is taken, 0 to 1; in play it stays below a third */
    public void tick(Chase.Kind kind, float cover) {
        age++;
        for (int i = 0; i < seen.length; i++) {
            if (cover < EYES[i][2]) seen[i] = 0;
            else if (++seen[i] > 60 && random.nextInt(50) == 0) seen[i] = 4; // it blinks
        }
        Stage t = Stage.now();
        if (cover > 0.02f && kind == Chase.Kind.FIRE) for (int i = 0; i < 1 + cover * 8; i++) spark(t);
        if (cover > 0.05f && kind == Chase.Kind.COLLAPSE && random.nextFloat() < cover * 3) crumb(t, cover);
        for (Bit b : bits) {
            b.age++;
            b.wasX = b.x;
            b.wasY = b.y;
            b.x += b.vx;
            b.y += b.vy;
            if (kind == Chase.Kind.FIRE) b.vx += (random.nextFloat() - 0.5f) * 1.4f;
            else b.vy += 0.9f;
        }
        bits.removeIf(b -> b.age >= b.life || b.y > t.high() + 8);
    }

    private Bit bit(float x, float y, float vx, float vy, int life, int size, int color) {
        Bit b = new Bit();
        b.x = b.wasX = x;
        b.y = b.wasY = y;
        b.vx = vx;
        b.vy = vy;
        b.life = life;
        b.size = size;
        b.color = color;
        bits.add(b);
        return b;
    }

    /** It comes from the edge and is carried up and inwards. */
    private void spark(Stage t) {
        boolean low = random.nextInt(3) > 0;
        float x = low ? random.nextFloat() * t.wide() : random.nextBoolean() ? 30 : t.wide() - 30;
        float y = low ? t.high() - 14 : t.high() * (0.4f + 0.5f * random.nextFloat());
        float in = Math.signum(t.wide() / 2f - x);
        bit(x, y, in * random.nextFloat() * 2.4f, -1.5f - random.nextFloat() * 4, 16 + random.nextInt(26), random.nextInt(4) == 0 ? 2 : 1, 0);
    }

    private void crumb(Stage t, float cover) {
        float x = random.nextFloat() * t.wide();
        for (int i = 0, n = 2 + random.nextInt(5); i < n; i++) {
            int grey = 0x26 + random.nextInt(0x38);
            bit(
                    x + random.nextInt(20) - 10,
                    t.high() * cover * 0.5f + random.nextInt(8),
                    random.nextFloat() * 2 - 1,
                    random.nextFloat() * 2,
                    60,
                    1 + random.nextInt(3),
                    0xFF000000 | grey << 16 | grey << 8 | grey + 10);
        }
    }

    public void draw(GuiGraphics g, Chase.Kind kind, float cover, float partial) {
        if (cover <= 0.004f) return;
        Stage t = Stage.now();
        var pose = g.pose();
        pose.pushPose();
        pose.scale(t.scale(), t.scale(), 1);
        g.flush();
        if (shader != null) frame(g, t, kind, cover, partial);
        if (kind == Chase.Kind.DARK) eyes(g, t, partial);
        g.drawManaged(() -> {
            for (Bit b : bits) {
                int x = Math.round(Mth.lerp(partial, b.wasX, b.x)), y = Math.round(Mth.lerp(partial, b.wasY, b.y));
                float left = 1 - (b.age + partial) / b.life;
                int c = b.color != 0
                        ? b.color
                        : Ui.fade(Ui.mix(0xFFE0400E, 0xFFFFE9A0, left), Mth.clamp(left * 2.5f, 0, 1));
                g.fill(x, y, x + b.size, y + b.size, c);
            }
        });
        pose.popPose();
    }

    private void frame(GuiGraphics g, Stage t, Chase.Kind kind, float cover, float partial) {
        String name = kind == Chase.Kind.COLLAPSE ? "rock" : kind == Chase.Kind.FIRE ? "fire" : "dark";
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(
                0, ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/chase/" + name + ".png"));
        shader.safeGetUniform("Size").set((float) t.wide(), (float) t.high());
        shader.safeGetUniform("Near").set(cover);
        shader.safeGetUniform("Kind").set(name.equals("rock") ? 0f : name.equals("fire") ? 1f : 2f);
        shader.safeGetUniform("Clock").set((age % 24000 + partial) / 20f);
        Matrix4f at = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int w = t.wide(), h = t.high();
        b.addVertex(at, 0, 0, 0).setUv(0, 0).setColor(-1);
        b.addVertex(at, 0, h, 0).setUv(0, h).setColor(-1);
        b.addVertex(at, w, h, 0).setUv(w, h).setColor(-1);
        b.addVertex(at, w, 0, 0).setUv(w, 0).setColor(-1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** They open one after another the nearer it is, and they look at the player. */
    private void eyes(GuiGraphics g, Stage t, float partial) {
        Quads q = new Quads(g, "chase/eyes", EYE_W * LIDS, EYE_H * 2);
        for (int i = 0; i < EYES.length; i++) {
            if (seen[i] == 0) continue;
            int lid = Math.min(LIDS - 1, seen[i] / 3), big = (int) EYES[i][3], gap = 9 * big;
            float x = EYES[i][0] < WIDE / 2f ? EYES[i][0] : t.wide() - WIDE + EYES[i][0];
            float y = EYES[i][1] < HIGH / 2f ? EYES[i][1] : t.high() - HIGH + EYES[i][1];
            float ax = t.wide() / 2f - x, ay = t.high() / 2f - y, far = Mth.sqrt(ax * ax + ay * ay) + 1;
            int dx = Math.round(ax / far * 3), dy = Math.round(ay / far * 1.4f);
            for (int side = -1; side <= 1; side += 2) {
                float ex = Math.round(x + side * gap - EYE_W * big / 2f), ey = Math.round(y - EYE_H * big / 2f);
                q.scaled(ex, ey, EYE_W, EYE_H, lid * EYE_W, 0, big);
                q.scaled(ex + dx * big, ey + (lid > 1 ? dy : 0) * big, EYE_W, EYE_H, lid * EYE_W, EYE_H, big);
            }
        }
        q.end();
    }
}
