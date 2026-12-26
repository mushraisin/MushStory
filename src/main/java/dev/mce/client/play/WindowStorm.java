package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.MceSounds;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import java.util.Optional;
import java.util.Random;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Rain behind the window of a place of blocks, and far lightning that comes into the room for a moment (D171). */
final class WindowStorm {
    private static final RenderType RAIN = RenderType.eyes(ResourceLocation.withDefaultNamespace("textures/environment/rain.png")),
            SKY = RenderType.eyes(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
    /** How far behind the wall it falls. */
    private static final double[] FAR = {-1.7, -2.6};

    private final Random random = new Random();
    /** From the left lower corner to the right upper one; null: no window there. */
    private double[] at;

    private double clock, next, since;
    private boolean heard;

    void open(double[] window) {
        at = window;
        clock = 0;
        since = 99;
        next = 4 + random.nextDouble() * 5;
    }

    void step(float dt) {
        if (at == null) return;
        clock += dt;
        since += dt;
        if (clock >= next) {
            since = 0;
            heard = false;
            next = clock + 12 + random.nextDouble() * 14;
        }
        if (!heard && since > 1.4 && since < 90) {
            heard = true;
            MceSounds.play(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 0.1f);
        }
    }

    /** 0 to 1: two short ones, then it dies away. */
    private float flash() {
        double a = Math.max(0, 1 - since / 0.16) * 0.55, b = since < 0.14 ? 0 : Math.max(0, 1 - (since - 0.14) / 0.6);
        return (float) Math.max(a, b * b);
    }

    void draw(PoseStack pose, MultiBufferSource to) {
        if (at == null) return;
        float light = flash();
        if (light > 0.01f) quad(pose, to.getBuffer(SKY), -3, new float[] {0, 0, 1, 1}, grey(0x5E6A8C, light * 0.55f), 0);
        for (int i = 0; i < FAR.length; i++) {
            float wide = (float) (at[2] - at[0]) / (3.2f - i), fall = (float) (clock * (1.5 - i * 0.45) % 1);
            float tall = (float) (at[3] - at[1]) / (12.8f - i * 4);
            quad(pose, to.getBuffer(RAIN), FAR[i], new float[] {i * 0.37f, -fall - tall, i * 0.37f + wide, -fall}, grey(0xFFDCA0, 0.62f - i * 0.2f + light * 0.7f), 0.25f);
        }
    }

    /** @param lean how far the upper edge is to the right */
    private void quad(PoseStack pose, VertexConsumer v, double z, float[] uv, int color, float lean) {
        // seen past the edge of the window it goes on for a little
        float x0 = (float) at[0] - 0.5f, x1 = (float) at[2] + 0.5f, y0 = (float) at[1] - 0.4f, y1 = (float) at[3] + 0.4f;
        float[][] p = {{x0, y0, uv[0], uv[3]}, {x1, y0, uv[2], uv[3]}, {x1 + lean, y1, uv[2], uv[1]}, {x0 + lean, y1, uv[0], uv[1]}};
        for (float[] c : p)
            v.addVertex(pose.last(), c[0], c[1], (float) z)
                    .setColor(color)
                    .setUv(c[2], c[3])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose.last(), 0, 0, 1);
    }

    private static int grey(int color, float much) {
        int out = 0xFF;
        for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.round((color >> s & 255) * Mth.clamp(much, 0, 1));
        return out;
    }

    void lamp(StoryLights lights, Vec3 middle, StoryLights.Room room) {
        float light = at == null ? 0 : flash();
        if (light < 0.01f) return;
        Vec3 from = middle.add((at[0] + at[2]) / 2 - 0.6, (at[1] + at[3]) / 2 + 0.4, 0.9);
        lights.add(this, from.toVector3f(), new Lamp(0x9DB8FF, 2.6 * light, 8, Optional.empty(), 0.35, 0.2, true, 0), room);
    }
}
