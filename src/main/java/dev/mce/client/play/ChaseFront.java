package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mce.data.model.Chase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** What rolls along behind the player, for whoever looks back (D162): dust, smoke over fire, or darkness with eyes. */
public final class ChaseFront {
    private static final ResourceLocation CLOUD = ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/chase/cloud.png"),
            EYES = ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/chase/eyes.png");
    private static final int LAYERS = 6, COLS = 10, ROWS = 8;
    /** Eyes in it: to the side as a part of its width, up, how large, after how many ticks they blink. */
    private static final float[][] LOOKS = {
        {-0.62f, 2.3f, 1.1f, 97}, {0.1f, 3.5f, 1.7f, 131}, {0.7f, 1.7f, 0.9f, 83}, {-0.2f, 1.2f, 0.8f, 109},
        {0.45f, 4.6f, 1.2f, 149}, {-0.8f, 4.1f, 0.8f, 71}
    };

    private Vec3 at, was, wanted;
    private float yaw, width, shown, shownWas;
    private int age;

    /** @param where null when there is none any more */
    public void on(Vec3 where, float yaw, float width) {
        if (where != null && (at == null || shown <= 0 || at.distanceToSqr(where) > 100)) at = was = where;
        wanted = where;
        if (where == null) return;
        this.yaw = at == was ? yaw : this.yaw + Mth.wrapDegrees(yaw - this.yaw) * 0.4f;
        this.width = width;
    }

    public void reset() {
        at = was = wanted = null;
        shown = shownWas = 0;
    }

    public void tick() {
        age++;
        shownWas = shown;
        shown = Mth.clamp(shown + (wanted != null ? 0.08f : -0.1f), 0, 1);
        if (at == null) return;
        was = at;
        if (wanted != null) at = at.lerp(wanted, 0.35);
    }

    public Vec3 at() {
        return at;
    }

    public void draw(RenderLevelStageEvent e, Chase.Kind kind) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || at == null || kind == Chase.Kind.NOBODY) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false), much = Mth.lerp(partial, shownWas, shown);
        if (much <= 0.01f) return;
        Vec3 eye = e.getCamera().getPosition(), here = was.lerp(at, partial);
        if (here.distanceToSqr(eye) > 96 * 96) return;
        float t = age + partial, turn = yaw * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(turn), 0, Mth.cos(turn)), side = new Vec3(-ahead.z, 0, ahead.x);
        RenderSystem.getModelViewStack().pushMatrix().set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        ChaseFrame.billows(() -> dust(kind, here, eye, ahead, side, t, much));
        if (kind == Chase.Kind.DARK) eyes(here.subtract(eye).add(ahead.scale(1.3)), ahead, side, t, much);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private void dust(Chase.Kind kind, Vec3 here, Vec3 eye, Vec3 ahead, Vec3 side, float t, float much) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderTexture(0, CLOUD);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float day = kind == Chase.Kind.DARK ? 1 : light(here);
        Vec3 from = here.subtract(eye);
        boolean behind = from.dot(ahead) > 0; // seen from its other side: the farther layers first
        for (int k = 0; k < LAYERS; k++) {
            int l = behind ? k : LAYERS - 1 - k;
            layer(b, from.add(ahead.scale(-0.9 * l)), ahead, side, l, t, kind, much, day);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
    }

    private static float light(Vec3 at) {
        var level = Minecraft.getInstance().level;
        if (level == null) return 1;
        int l = LevelRenderer.getLightColor(level, BlockPos.containing(at.add(0, 2, 0)));
        float sky = LightTexture.sky(l) / 15f * level.getSkyDarken(1), block = LightTexture.block(l) / 15f;
        return 0.16f + 0.84f * Math.max(sky, block);
    }

    private void layer(
            BufferBuilder b, Vec3 from, Vec3 ahead, Vec3 side, int l, float t, Chase.Kind kind, float much, float day) {
        float wide = width + 2.5f + l * 0.4f, high = 5.6f + l * 0.7f;
        Vec3[][] p = new Vec3[ROWS + 1][COLS + 1];
        int[][] c = new int[ROWS + 1][COLS + 1];
        for (int r = 0; r <= ROWS; r++)
            for (int i = 0; i <= COLS; i++) {
                float up = r / (float) ROWS, x = i / (float) COLS * 2 - 1;
                // it leans over like a wave and swells
                double out = 1.5 * Math.sin(up * 2.6) - 1.6 * x * x + 0.35 * Math.sin(t * 0.13 + x * 3 + l * 1.7 + up * 4);
                double tall = up * high * (1 - 0.22 * x * x) - 0.4 + 0.25 * up * Math.sin(t * 0.09 + x * 5 + l);
                p[r][i] = from.add(ahead.scale(out)).add(side.scale(x * wide)).add(0, tall, 0);
                float edge = Mth.clamp((1 - Math.abs(x)) * 2.4f, 0, 1) * Mth.clamp((1 - up) * 2, 0, 1);
                edge *= Mth.clamp(((float) p[r][i].length() - 2.2f) / 3, 0, 1); // never right before the eyes
                c[r][i] = color(kind, up, l, day, edge * much);
            }
        float u0 = l * 0.37f, v0 = l * 0.21f + t * 0.011f * (1 + l * 0.12f);
        for (int r = 0; r < ROWS; r++)
            for (int i = 0; i < COLS; i++)
                for (int n = 0; n < 4; n++) {
                    int rr = r + (n == 1 || n == 2 ? 1 : 0), ii = i + (n > 1 ? 1 : 0);
                    Vec3 v = p[rr][ii];
                    b.addVertex((float) v.x, (float) v.y, (float) v.z)
                            .setUv(u0 + (ii / (float) COLS * 2 - 1) * wide / 8, v0 - rr / (float) ROWS * high / 8)
                            .setColor(c[rr][ii]);
                }
    }

    private static int color(Chase.Kind kind, float up, int l, float day, float alpha) {
        float r, g, b;
        switch (kind) {
            case FIRE -> {
                float hot = Mth.clamp(1.15f - up * 1.9f, 0, 1);
                r = Mth.lerp(hot, 0.20f * day, 1.15f);
                g = Mth.lerp(hot, 0.17f * day, 0.44f);
                b = Mth.lerp(hot, 0.18f * day, 0.10f);
            }
            case DARK -> {
                r = 0.085f;
                g = 0.07f;
                b = 0.15f;
            }
            default -> {
                r = 0.66f * day;
                g = 0.57f * day;
                b = 0.48f * day;
            }
        }
        float deep = 1 - l * 0.07f;
        return Math.round(255 * Mth.clamp(alpha, 0, 1)) << 24
                | Math.round(255 * Math.min(1, r * deep)) << 16
                | Math.round(255 * Math.min(1, g * deep)) << 8
                | Math.round(255 * Math.min(1, b * deep));
    }

    private void eyes(Vec3 from, Vec3 ahead, Vec3 side, float t, float much) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, EYES);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int c = Math.round(255 * much) << 24 | 0xFFFFFF;
        for (float[] k : LOOKS) {
            float blink = (t + k[3] * 3) % k[3];
            int lid = blink < 3 ? 0 : blink < 5 ? 1 : blink < 8 ? 2 : 3;
            Vec3 mid = from.add(side.scale(k[0] * width + 0.15 * Math.sin(t * 0.07 + k[3])))
                    .add(0, k[1] + 0.12 * Math.sin(t * 0.09 + k[3] * 2), 0)
                    .add(ahead.scale(-1.2 * k[0] * k[0]));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 one = mid.add(side.scale(s * 0.36 * k[2]));
                eye(b, one, side, k[2], lid, 0, c);
                // the pupil keeps to the player
                Vec3 to = one.scale(-1).normalize();
                Vec3 look = one.add(side.scale(to.dot(side) * 0.12 * k[2])).add(0, to.y * 0.05 * k[2], 0).add(ahead.scale(0.02));
                eye(b, look, side, k[2], lid, 1, c);
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void eye(BufferBuilder b, Vec3 mid, Vec3 side, float size, int lid, int row, int c) {
        double w = size * 15 / 48, h = size * 11 / 48;
        float u0 = lid / 4f, u1 = u0 + 0.25f, v0 = row / 2f, v1 = v0 + 0.5f;
        for (int n = 0; n < 4; n++) {
            boolean right = n == 1 || n == 2, up = n > 1;
            Vec3 v = mid.add(side.scale(right ? w : -w)).add(0, up ? h : -h, 0);
            b.addVertex((float) v.x, (float) v.y, (float) v.z).setUv(right ? u1 : u0, up ? v0 : v1).setColor(c);
        }
    }
}
