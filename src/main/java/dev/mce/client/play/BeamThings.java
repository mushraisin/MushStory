package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** What stands in the world of a riddle with beams (D163). Pictures: tools/make_beam.py. */
final class BeamThings {
    /** The points of the riddle are so many dots above the ground. */
    static final float LOW = -20;

    private static final int GLASS_X = 13, GLASS_Y = 19;
    private static final float GLASS_RX = 7.4f, GLASS_RY = 8.8f;

    private final PoseStack pose;
    private final MultiBufferSource to;
    private final Vec3 eye;

    BeamThings(PoseStack pose, MultiBufferSource to, Vec3 eye) {
        this.pose = pose;
        this.to = to;
        this.eye = eye;
    }

    private static Slab slab(String name) {
        return Slab.of("beam/" + name);
    }

    static int glow(Vec3 at) {
        return LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(at));
    }

    /** Around a point, in dots of a block. */
    private void at(Vec3 at, Runnable draw) {
        pose.pushPose();
        pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        draw.run();
        pose.popPose();
    }

    private void turned(float degrees, Runnable draw) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(degrees));
        draw.run();
        pose.popPose();
    }

    /** A picture that lies, its middle over the middle. */
    private void lying(String name, float x, float y, float z, float deep, float turn, int light) {
        Slab s = slab(name);
        pose.pushPose();
        pose.translate(x, y + deep / 2, z);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        s.draw(pose, to, 0, -s.high / 2f, 0, deep, light, -1);
        pose.popPose();
    }

    /** Pictures that stand across each other look round. */
    private void round(String name, float bottom, float deep, int light) {
        for (int i = 0; i < 2; i++) {
            float in = i * 0.06f; // sides that lie in each other would flicker
            turned(i * 90, () -> slab(name).draw(pose, to, 0, bottom - in, 0, deep - 2 * in, light, -1));
        }
    }

    void mirror(Vec3 at, float turn, boolean aimed) {
        int light = Slab.light(glow(at), aimed ? 0.8f : 0);
        at(at, () -> {
            lying("foot", 0, LOW, 0, 3, 0, glow(at));
            lying("gear", 0, LOW + 3, 0, 2, -turn, light);
            crank(turn * 2, light);
            round("neck", LOW + 5, 6, light);
            turned(-turn, () -> {
                Slab frame = slab("mirror");
                float low = GLASS_Y - frame.high;
                frame.draw(pose, to, 0, low, 0, 3, light, -1);
                slab("back").draw(pose, to, 0, low, -0.7f, 1, light, -1);
                glass(at, turn, light);
            });
        });
    }

    /** A small wheel with a handle beside the large one: it is what the mirror is turned with. */
    private void crank(float turn, int light) {
        pose.pushPose();
        pose.translate(9.5f, 0, 9.5f);
        lying("roof3", 0, LOW, 0, 2, 0, light);
        lying("pinion", 0, LOW + 3, 0, 2, turn, light);
        turned(turn, () -> slab("crank").draw(pose, to, 1.5f, LOW + 2, 0, 1.6f, light, -1));
        pose.popPose();
    }

    /**
     * What is seen in the glass: a painted land around, looked up where the look goes after the glass. Row by row, so the
     * round edge stays an edge of dots.
     */
    private void glass(Vec3 at, float turn, int light) {
        Slab view = slab("view");
        float a = turn * Mth.DEG_TO_RAD;
        Vec3 out = new Vec3(-Mth.sin(a), 0, Mth.cos(a)), right = new Vec3(Mth.cos(a), 0, Mth.sin(a));
        if (eye.subtract(at).dot(out) <= 0) return; // it is looked at from behind
        var pen = new Slab.Pen(to.getBuffer(RenderType.entityCutoutNoCull(view.file())), pose.last(), light, sky(), view.wide, view.high);
        for (int row = 0; row < 18; row++) {
            float up = 9 - row, in = (up - 0.5f) / GLASS_RY;
            int half = Math.round(GLASS_RX * Mth.sqrt(Math.max(0, 1 - in * in)));
            if (half == 0) continue;
            float[] uv = new float[8];
            float[] v = {-half, up, 0.4f, -half, up - 1, 0.4f, half, up - 1, 0.4f, half, up, 0.4f};
            for (int i = 0; i < 4; i++) {
                Vec3 look = at.add(right.scale(v[i * 3] / 16)).add(0, v[i * 3 + 1] / 16, 0).subtract(eye).normalize();
                Vec3 on = look.subtract(out.scale(2 * look.dot(out)));
                float yaw = (float) Math.toDegrees(Mth.atan2(on.x, on.z));
                uv[i * 2] = yaw * 128 / 180;
                uv[i * 2 + 1] = Mth.clamp(26 - (float) Math.toDegrees(Math.asin(Mth.clamp(on.y, -1, 1))) * 0.7f, 0.1f, 39.9f);
            }
            for (int i = 1; i < 4; i++) // not the long way round
                uv[i * 2] = uv[0] + Mth.wrapDegrees((uv[i * 2] - uv[0]) * 180 / 128) * 128 / 180;
            pen.quad(1, 0, 0, 1, v, uv);
        }
        Slab dirt = slab("glass");
        var over = new Slab.Pen(to.getBuffer(RenderType.entityTranslucent(dirt.file())), pose.last(), light, -1, dirt.wide, dirt.high);
        float x0 = -GLASS_X, y1 = GLASS_Y, y0 = GLASS_Y - dirt.high;
        over.quad(1, 0, 0, 1, new float[] {x0, y1, 0.5f, x0, y0, 0.5f, -x0, y0, 0.5f, -x0, y1, 0.5f}, 0, 0, dirt.wide, dirt.high);
    }

    /** The land in the glass has the colour of the day. */
    private static int sky() {
        Minecraft mc = Minecraft.getInstance();
        Vec3 c = mc.level.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(), 1);
        double most = Math.max(0.05, Math.max(c.x, Math.max(c.y, c.z))), much = 0.18 + 0.82 * Math.min(1, most);
        int out = 0xFF;
        for (double k : new double[] {c.x, c.y, c.z})
            out = out << 8 | (int) (255 * Math.min(1, much * (0.72 + 0.28 * k / most)));
        return out;
    }

    /** A lantern of a lighthouse; its lens looks where the beam goes. */
    void lamp(Vec3 at, float turn, float time) {
        int light = glow(at), own = Slab.light(light, 1);
        at(at, () -> {
            lying("foot", 0, LOW, 0, 3, 0, light);
            round("post", LOW + 3, 8, light);
            turned(-turn, () -> {
                for (int i = 0; i < 4; i++) {
                    float in = i % 2 * 0.06f; // the corners of two sides must not lie in each other
                    turned(i * 90, () -> slab("wall").draw(pose, to, 0, -11 + in, 8 - in, 2, own, -1));
                }
                lying("roof", 0, 11, 0, 2, 0, light);
                lying("roof2", 0, 13, 0, 2, 0, light);
                lying("roof3", 0, 15, 0, 3, 0, light);
                Slab lens = slab("lens");
                lens.draw(pose, to, 0, -11, 10, 3, own, -1);
            });
        });
    }

    /** @param shine 0 to 1, {@code color} of the light it has got */
    void crystal(Vec3 at, float shine, int color, float time) {
        int light = glow(at), own = Slab.light(light, shine);
        // asleep it is dull; awake it has the colour of the beam, its brightest sides are white
        int dull = 0xFF9A98C0, lit = 0xFF000000 | mix(color, 0xFFFFFF, 0.35f);
        int tint = 0xFF000000 | mix(dull, lit, shine);
        at(at, () -> {
            lying("foot", 0, LOW, 0, 3, 0, light);
            for (int i = 0; i < 2; i++)
                turned(45 + i * 90, () -> slab("claw").draw(pose, to, 0, LOW + 3, 0, 3, light, -1));
            shard("shard1", 45, 0, 0, 0, own, tint);
            for (int i = 0; i < 3; i++)
                shard(i == 0 ? "shard2" : "shard3", 20 + i * 120, 3.4f, 16 + 5 * i, 1, own, tint);
        });
    }

    /** A pillar with four sides that gets thinner step by step at its end; the picture goes round it. */
    private void shard(String name, float turn, float out, float lean, float down, int light, int tint) {
        Slab s = slab(name);
        int wide = s.wide / 2, tip = s.high - (wide + 1) / 2 * 2;
        turned(turn, () -> {
            pose.translate(0, LOW + 6 - down, out);
            pose.mulPose(Axis.XP.rotationDegrees(lean));
            pose.mulPose(Axis.YP.rotationDegrees(45));
            var pen = new Slab.Pen(
                    to.getBuffer(RenderType.entityCutoutNoCull(s.file())), pose.last(), light, tint, s.wide, s.high);
            pillar(pen, wide / 2f, 0, tip, wide, s.high);
            for (int w = wide - 2, y = tip; w > 0; w -= 2, y += 2) pillar(pen, w / 2f, y, y + 2, wide, s.high);
        });
    }

    private static void pillar(Slab.Pen pen, float r, float low, float top, int wide, int high) {
        float u = wide / 2f - r, w = 2 * r, v = high - top, h = top - low;
        pen.quad(1, 0, 0, 1, new float[] {-r, top, r, -r, low, r, r, low, r, r, top, r}, u, v, w, h);
        pen.quad(0.8f, 1, 0, 0, new float[] {r, top, r, r, low, r, r, low, -r, r, top, -r}, wide + u, v, w, h);
        pen.quad(0.9f, 0, 0, -1, new float[] {r, top, -r, r, low, -r, -r, low, -r, -r, top, -r}, u, v, w, h);
        pen.quad(0.72f, -1, 0, 0, new float[] {-r, top, -r, -r, low, -r, -r, low, r, -r, top, r}, wide + u, v, w, h);
        pen.quad(1.0f, 0, 1, 0, new float[] {-r, top, -r, -r, top, r, r, top, r, r, top, -r}, u, 0, w, w);
    }

    static int mix(int a, int b, float part) {
        int out = 0;
        for (int s = 16; s >= 0; s -= 8) out |= Math.round(Mth.lerp(part, a >> s & 255, b >> s & 255)) << s;
        return out;
    }

    /** So that nothing here is kept longer than one frame. */
    static void with(PoseStack pose, MultiBufferSource to, Vec3 eye, Consumer<BeamThings> draw) {
        draw.accept(new BeamThings(pose, to, eye));
    }
}
