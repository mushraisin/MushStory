package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.data.model.Power;
import dev.mce.runtime.terrain.Surface;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Bits of the ground that come off and go up slowly where nothing weighs (D282). */
final class Crumbs {
    /** One bit for some of the squares of this size, and so far from the eye they are seen. */
    private static final int SQUARE = 3, SEEN = 30;
    /** Ticks the ground under one is remembered. */
    private static final int KEEPS = 60;

    private record Ground(int y, BlockState block, int read) {}

    private final Map<Long, Ground> ground = new HashMap<>();

    void forget() {
        ground.clear();
    }

    void draw(RenderLevelStageEvent e, SeenPower p, Power.Weightless w, float partial) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        float much = p.come(partial) * (1 - p.away(partial));
        if (level == null || much <= 0) return;
        Vec3 eye = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource to = mc.renderBuffers().bufferSource();
        int cx = Mth.floor(eye.x / SQUARE), cz = Mth.floor(eye.z / SQUARE), n = SEEN / SQUARE;
        for (int i = cx - n; i <= cx + n; i++)
            for (int j = cz - n; j <= cz + n; j++) {
                double own = Surface.chance(i, 5, j);
                if (own > 0.5) continue;
                double x = (i + 0.15 + 0.7 * Surface.chance(i, 1, j)) * SQUARE, z = (j + 0.15 + 0.7 * Surface.chance(i, 2, j)) * SQUARE;
                if (Math.hypot(x - p.at.x, z - p.at.z) > w.radius() || Math.hypot(x - eye.x, z - eye.z) > SEEN) continue;
                bit(level, p, w, i, j, x, z, own * 2, much, eye, pose, to, partial);
            }
        to.endBatch();
    }

    private void bit(
            ClientLevel level, SeenPower p, Power.Weightless w, int i, int j, double x, double z, double own, float much, Vec3 eye, PoseStack pose, MultiBufferSource to, float partial) {
        Ground g = ground(level, p, (long) i << 32 ^ j & 0xFFFFFFFFL, x, z);
        if (g.block == null) return;
        double t = p.age + partial, high = Math.max(2, w.high() * (0.35 + 0.6 * Surface.chance(i, 3, j))), last = 260 + 420 * own;
        double at = t / last + Surface.chance(i, 4, j), round = Math.floor(at), in = at - round;
        double y = g.y + 0.6 + high * (1 - (1 - in) * (1 - in)) * 0.9 + 0.12 * Math.sin(t * 0.05 + own * 20);
        float size = (float) (0.13 + 0.6 * Math.pow(Surface.chance(i, 6, j), 2.6)) * much * (float) Mth.clamp(Math.min(in * 9, (1 - in) * 6), 0, 1);
        if (size < 0.02f) return;
        pose.pushPose();
        pose.translate(x + 0.35 * Math.sin(t * 0.021 + own * 9) - eye.x, y - eye.y, z + 0.35 * Math.cos(t * 0.017 + own * 7) - eye.z);
        pose.mulPose(Axis.YP.rotationDegrees((float) (t * (0.5 + own) + own * 360)));
        pose.mulPose(Axis.XP.rotationDegrees((float) (t * (0.9 - own) + own * 200)));
        pose.scale(size, size, size);
        pose.translate(-0.5, -0.5, -0.5);
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z));
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(g.block, pose, to, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
    }

    private Ground ground(ClientLevel level, SeenPower p, long key, double x, double z) {
        Ground g = ground.get(key);
        if (g != null && p.age - g.read < KEEPS && p.age >= g.read) return g;
        int bx = Mth.floor(x), bz = Mth.floor(z);
        var top = Surface.top(level, bx, bz, Mth.floor(p.at.y + 0.01) - 1);
        BlockState s = top.isEmpty() ? null : level.getBlockState(new BlockPos(bx, top.getAsInt(), bz));
        // what was under the grass comes off more often than the grass itself
        if (s != null && s.is(Blocks.GRASS_BLOCK) && Surface.chance(bx, 9, bz) < 0.6) s = Blocks.DIRT.defaultBlockState();
        g = new Ground(top.orElse(0), s, p.age);
        ground.put(key, g);
        return g;
    }
}
