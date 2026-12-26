package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The light of a riddle with beams (D163): threads of light in dusty air, made of dots like all else. */
final class BeamLight {
    private static final RenderType RAY =
            RenderType.eyes(ResourceLocation.fromNamespaceAndPath("mce", "textures/play/beam/ray.png"));
    private static final float DOT = 1 / 16f;

    private final PoseStack.Pose pose;
    private final VertexConsumer to;
    private final Vec3 eye;
    private final float time;

    static RenderType ray() {
        return RAY;
    }

    /** @param to of {@link dev.mce.client.ui.Cuboids#shine()} or of {@link #ray()}: one at a time */
    BeamLight(PoseStack pose, VertexConsumer to, Vec3 eye, float time) {
        this.pose = pose.last();
        this.to = to;
        this.eye = eye;
        this.time = time;
    }

    void rays(List<Vec3> way, int color, float much) {
        float gone = 0;
        for (int i = 1; i < way.size(); i++) {
            Vec3 a = way.get(i - 1), b = way.get(i);
            if (i == 1) a = a.add(b.subtract(a).normalize().scale(0.7)); // out of the lens
            float long_ = (float) a.distanceTo(b);
            float day = day(), left = much * (1 - 0.24f * day); // on a bright sky light is soon nothing but white
            strip(a, b, 0.25f, gone, long_, dim(color, 0.6f * left));
            strip(a, b, 0.08f - 0.035f * day, gone * 1.7f, long_, dim(BeamThings.mix(color, 0xFFFFFF, 1 - 0.45f * day), 0.8f * left));
            gone += long_;
        }
    }

    /** How bright the world is around the eye, 0 to 1. */
    private float day() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        int sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, net.minecraft.core.BlockPos.containing(eye));
        return Mth.clamp((level.getSkyDarken(1) - 0.2f) / 0.8f, 0, 1) * sky / 15f;
    }

    private static int dim(int color, float much) {
        int out = 0xFF;
        for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.round((color >> s & 255) * Mth.clamp(much, 0, 1));
        return out;
    }

    /** It always looks at the eye. */
    private void strip(Vec3 from, Vec3 till, float half, float gone, float long_, int color) {
        Vec3 a = from.subtract(eye), b = till.subtract(eye), way = b.subtract(a);
        Vec3 near = a.subtract(way.scale(a.dot(way) / Math.max(1e-6, way.lengthSqr())));
        Vec3 side = way.cross(near).normalize().scale(half);
        float v0 = gone / 4 - time * 0.006f, v1 = v0 + long_ / 4;
        Vec3[] p = {a.subtract(side), a.add(side), b.add(side), b.subtract(side)};
        float[] uv = {0, v0, 1, v0, 1, v1, 0, v1};
        for (int k = 0; k < 8; k++) { // from both sides
            int i = k < 4 ? k : 7 - k;
            to.addVertex(pose, (float) p[i].x, (float) p[i].y, (float) p[i].z)
                    .setColor(color)
                    .setUv(uv[i * 2], uv[i * 2 + 1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, 0, 1, 0);
        }
    }

    /** Dust that is only seen where the light goes. */
    void dust(List<Vec3> way, int color) {
        for (int i = 1; i < way.size(); i++) {
            Vec3 a = way.get(i - 1), d = way.get(i).subtract(a);
            double long_ = d.length();
            Vec3 on = d.normalize(), side = new Vec3(-on.z, 0, on.x);
            for (int n = 0; n < Math.min(160, long_ * 7); n++) {
                float own = Mth.frac(n * 0.6180f + i * 0.37f), other = Mth.frac(n * 0.7548f), third = Mth.frac(n * 0.5698f);
                double s = Mth.frac(own + time * 0.0007f * (0.4f + other)) * long_;
                Vec3 at = a.add(on.scale(s))
                        .add(side.scale((other - 0.5) * 0.5 + 0.05 * Math.sin(time * 0.03 + n)))
                        .add(0, (third - 0.5) * 0.5 + 0.06 * Math.sin(time * 0.021 + n * 2.1), 0);
                if (at.distanceToSqr(eye) > 26 * 26) continue;
                float much = Math.max(0, Mth.sin(time * 0.05f * (0.5f + third) + n)) * 0.9f;
                dot(at, 0.32f + 0.4f * third, Ui.fade(0xFF000000 | BeamThings.mix(color, 0xFFFFFF, 0.6f), much));
            }
        }
    }

    /** @param size in dots of a block; {@code much} is how bright it is, 0 to 1 */
    void mote(Vec3 at, float size, int color, float much) {
        dot(at, size, Ui.fade(0xFF000000 | color, Mth.clamp(much, 0, 1)));
    }

    private void dot(Vec3 at, float size, int color) {
        if (color >>> 24 < 8) return;
        Vec3 look = at.subtract(eye), side = look.cross(new Vec3(0, 1, 0)).normalize().scale(size * DOT / 2);
        Vec3 up = side.cross(look).normalize().scale(size * DOT / 2);
        flat(look.subtract(side).add(up), look.subtract(side).subtract(up), look.add(side).subtract(up), look.add(side).add(up), color);
    }

    private void flat(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        for (int turn = 0; turn < 2; turn++)
            for (Vec3 v : turn == 0 ? List.of(a, b, c, d) : List.of(d, c, b, a))
                to.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(color);
    }

    /** A star of dots around a point, turned to the eye. */
    void star(Vec3 at, float size, int color, float much) {
        Vec3 look = at.subtract(eye), side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look).normalize();
        Vec3 near = look.subtract(look.normalize().scale(0.18));
        int n = Math.round(size);
        float bright = 1 - 0.1f * day();
        for (int x = -n; x <= n; x++)
            for (int y = -n; y <= n; y++) {
                float far = Mth.sqrt(x * x + y * y) / size, cross = Math.min(Math.abs(x), Math.abs(y));
                float k = Math.max(1 - far * 1.7f, cross == 0 ? 1 - far : 0) * much * bright;
                if (k <= 0.04f) continue;
                int c = Ui.fade(0xFF000000 | BeamThings.mix(color, 0xFFFFFF, Math.max(0, 1 - far * 2.4f)), Math.min(1, k * 1.2f));
                Vec3 l = side.scale(x * DOT - DOT / 2), r = side.scale(x * DOT + DOT / 2);
                Vec3 t = up.scale(y * DOT + DOT / 2), b = up.scale(y * DOT - DOT / 2);
                flat(near.add(l).add(t), near.add(l).add(b), near.add(r).add(b), near.add(r).add(t), c);
            }
    }

    /** What a lit crystal throws on the ground: rays of dots that go round slowly. */
    void ground(Vec3 at, int color, float much) {
        Vec3 low = at.add(0, BeamThings.LOW * DOT + 0.02, 0).subtract(eye);
        for (int x = -30; x <= 30; x++)
            for (int z = -30; z <= 30; z++) {
                float far = Mth.sqrt(x * x + z * z) / 30;
                if (far > 1 || far < 0.24f) continue;
                float a = (float) Mth.atan2(z, x) + time * 0.006f;
                float ray = Math.max(Mth.cos(a * 7) - 0.35f, 0.8f * Mth.cos(a * 4 - time * 0.014f) - 0.35f);
                float k = Mth.floor(Mth.clamp(ray * 1.5f, 0, 1) * (1 - far) * 5) / 5f * much;
                if (k <= 0.03f) continue;
                double x0 = low.x + x * DOT, z0 = low.z + z * DOT;
                int c = Ui.fade(0xFF000000 | color, k * 0.75f);
                flat(
                        new Vec3(x0, low.y, z0),
                        new Vec3(x0, low.y, z0 + DOT),
                        new Vec3(x0 + DOT, low.y, z0 + DOT),
                        new Vec3(x0 + DOT, low.y, z0),
                        c);
            }
    }

    /** Runs over the ground once when all of them shine. */
    void wave(Vec3 at, float age, int color) {
        float t = age / 34;
        if (t >= 1) return;
        float r = 1 + 13 * (1 - (1 - t) * (1 - t));
        Vec3 low = at.add(0, BeamThings.LOW * DOT + 0.03, 0).subtract(eye);
        int n = Math.round(r * 40);
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * i / n, own = Mth.frac(i * 0.618f);
            for (int k = 0; k < 5; k++) {
                float rr = r - k * 0.11f - own * 0.25f;
                double x = Math.floor((low.x + eye.x + Mth.cos(a) * rr) * 16) / 16 - eye.x;
                double z = Math.floor((low.z + eye.z + Mth.sin(a) * rr) * 16) / 16 - eye.z;
                int c = Ui.fade(0xFF000000 | BeamThings.mix(color, 0xFFFFFF, k == 0 ? 0.6f : 0), (1 - t) * (1 - k * 0.19f));
                flat(
                        new Vec3(x, low.y, z),
                        new Vec3(x, low.y, z + DOT),
                        new Vec3(x + DOT, low.y, z + DOT),
                        new Vec3(x + DOT, low.y, z),
                        c);
            }
        }
    }
}
