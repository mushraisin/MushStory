package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The time until a large event as digits of blocks in the sky (D277); blocks fly from one digit to the next. */
final class HappeningClock {
    private static final int ROWS = 5, FULL = 0xF000F0, FLIES = 9, FALLS = 46;
    private static final String[] DIGITS = {
        "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001001010010", "111101111101111", "111101111001111"
    };

    /** One block: where it was, where it goes, how large it is at both ends. */
    private static final class Cube {
        float x, y, z, fromX, fromY, fromZ, toX, toY;
        float size, fromSize, toSize;
        int age, wait;
        float vx, vy, vz, spin;
    }

    private final List<Cube> cubes = new ArrayList<>();
    private final Random random = new Random();
    private String shown = "";
    private float beat, beatWas, yaw = Float.NaN, yawWas;
    private boolean falls;
    private int age;

    /** Nothing of it is to be drawn. */
    boolean gone() {
        return cubes.isEmpty();
    }

    static String words(int seconds) {
        if (seconds >= 3600) return String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return seconds >= 60 ? String.format("%d:%02d", seconds / 60, seconds % 60) : "" + seconds;
    }

    private static List<float[]> cells(String s) {
        List<float[]> out = new ArrayList<>();
        int w = -1;
        for (char c : s.toCharArray()) w += c == ':' ? 2 : 4;
        float x = -(w - 1) / 2f;
        for (char c : s.toCharArray()) {
            if (c == ':') {
                out.add(new float[] {x, 1});
                out.add(new float[] {x, 3});
                x += 2;
                continue;
            }
            String d = DIGITS[c - '0'];
            for (int i = 0; i < 15; i++) if (d.charAt(i) == '1') out.add(new float[] {x + i % 3, ROWS - 1 - i / 3});
            x += 4;
        }
        return out;
    }

    void show(int seconds) {
        String now = words(seconds);
        if (falls || now.equals(shown)) return;
        shown = now;
        beat = 1;
        List<float[]> want = cells(now);
        List<Cube> free = new ArrayList<>(cubes);
        want.removeIf(c -> { // those that are where they have to be stay there
            for (Cube q : free)
                if (q.toSize > 0 && Math.abs(q.toX - c[0]) < 0.01f && Math.abs(q.toY - c[1]) < 0.01f) return free.remove(q);
            return false;
        });
        for (float[] c : want) {
            Cube best = null;
            for (Cube q : free) if (q.toSize > 0 && (best == null || far(q, c) < far(best, c))) best = q;
            if (best != null) free.remove(best);
            else {
                best = new Cube();
                best.x = c[0];
                best.y = c[1] + 1.5f;
                cubes.add(best);
            }
            goes(best, c[0], c[1], 1);
        }
        for (Cube q : free) if (q.toSize > 0) goes(q, q.toX, q.toY, 0);
    }

    private static float far(Cube q, float[] c) {
        return Mth.square(q.toX - c[0]) + Mth.square(q.toY - c[1]);
    }

    private void goes(Cube q, float x, float y, float size) {
        q.fromX = q.x;
        q.fromY = q.y;
        q.fromZ = q.z;
        q.fromSize = q.size;
        q.toX = x;
        q.toY = y;
        q.toSize = size;
        q.age = 0;
        q.wait = random.nextInt(3);
    }

    /** It is time: all of it bursts. */
    void burst() {
        if (falls) return;
        falls = true;
        for (Cube q : cubes) {
            float d = Math.max(0.5f, Mth.sqrt(q.x * q.x + Mth.square(q.y - 2)));
            q.vx = q.x / d * (0.2f + random.nextFloat() * 0.35f);
            q.vy = (q.y - 2) / d * 0.3f + 0.25f + random.nextFloat() * 0.3f;
            q.vz = (random.nextFloat() - 0.5f) * 0.9f;
            q.spin = (random.nextFloat() - 0.5f) * 0.7f;
            q.age = 0;
        }
    }

    void clear() {
        cubes.clear();
        shown = "";
        falls = false;
        yaw = Float.NaN;
    }

    void tick(Vec3 at, Vec3 eye) {
        age++;
        beatWas = beat;
        beat *= 0.8f;
        float to = (float) Math.atan2(eye.x - at.x, eye.z - at.z);
        if (Float.isNaN(yaw)) yaw = yawWas = to;
        yawWas = yaw;
        float d = Mth.wrapDegrees((to - yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        if (!falls) yaw += d * 0.12f;
        for (Cube q : cubes) {
            if (falls) {
                q.age++;
                q.x += q.vx;
                q.y += q.vy;
                q.z += q.vz;
                q.vy -= 0.035f;
                q.size = 1 - Mth.square(q.age / (float) FALLS);
                continue;
            }
            if (q.wait > 0) q.wait--;
            else if (q.age < FLIES) q.age++;
        }
        cubes.removeIf(q -> falls ? q.age >= FALLS : q.toSize == 0 && q.age >= FLIES);
    }

    void draw(PoseStack pose, Vec3 at, double high, BlockState block, float partial) {
        Minecraft mc = Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        float cell = (float) high / ROWS, pulse = 1 + 0.05f * Mth.lerp(partial, beatWas, beat);
        pose.pushPose();
        pose.translate(at.x, at.y + Mth.sin((age + partial) * 0.05f) * 0.06 * high, at.z);
        pose.mulPose(Axis.YP.rotation(Mth.lerp(partial, yawWas, yaw)));
        pose.scale(cell, cell, cell);
        for (Cube q : cubes) {
            float x, y, z, size;
            if (falls) {
                x = q.x + q.vx * partial;
                y = q.y + q.vy * partial;
                z = q.z + q.vz * partial;
                size = q.size;
            } else {
                float t = Mth.clamp((q.age + (q.wait > 0 || q.age >= FLIES ? 0 : partial)) / FLIES, 0, 1), k = t * t * (3 - 2 * t);
                x = q.x = Mth.lerp(k, q.fromX, q.toX);
                y = q.y = Mth.lerp(k, q.fromY, q.toY);
                boolean far = Math.abs(q.fromX - q.toX) + Math.abs(q.fromY - q.toY) > 0.01f;
                z = q.z = Mth.lerp(k, q.fromZ, 0) + (far ? Mth.sin(k * Mth.PI) * 0.9f : 0);
                size = q.size = Mth.lerp(k, q.fromSize, q.toSize);
            }
            if (size <= 0.01f) continue;
            pose.pushPose();
            pose.translate(x, y + 0.5f, z);
            if (falls) pose.mulPose(Axis.XP.rotation((q.age + partial) * q.spin));
            size *= 0.95f * pulse;
            pose.scale(size, size, size);
            pose.translate(-0.5f, -0.5f, -0.5f);
            // what shines by itself has no dark side: whatever is seen from the front and from below is lit as from above
            if (!falls && block.getLightEmission() > 0) pose.last().normal().set(0, 0.25f, 0, 0, -1, 0, 0, 1, 0);
            mc.getBlockRenderer().renderSingleBlock(block, pose, buffers, FULL, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
        buffers.endBatch();
    }
}
