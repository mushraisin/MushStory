package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.mce.client.sky.SkyStage;
import dev.mce.client.ui.Cuboids;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What comes from the sky in {@link DisasterView}. */
final class Meteors {
    /** As long as the server waits before it hurts. */
    private static final int FALL = 40;

    private static final int TAIL = 14;

    private static final ResourceLocation SUN =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/disaster/eclipse.png");

    private Meteors() {}

    /** @param at where it comes down */
    record One(Vec3 at, int since, float side) {
        Vec3 where(float t) {
            float left = 1 - t;
            return at.add(Math.cos(side) * 40 * left, 58 * left, Math.sin(side) * 40 * left);
        }

        /** @return true when it is over */
        boolean tick(LocalPlayer p, int age, RandomSource r, Runnable shake) {
            float t = (age - since) / (float) FALL;
            var level = p.level();
            if (t < 1) {
                Vec3 now = where(t), was = where(t - 1f / FALL);
                for (int i = 0; i < 10; i++) {
                    Vec3 q = was.lerp(now, r.nextDouble());
                    level.addAlwaysVisibleParticle(
                            i < 4 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.FLAME,
                            true,
                            q.x + r.triangle(0, 0.7),
                            q.y + r.triangle(0, 0.7),
                            q.z + r.triangle(0, 0.7),
                            0,
                            0.02,
                            0);
                }
                return false;
            }
            level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, true, at.x, at.y + 0.5, at.z, 0, 0, 0);
            var ground = level.getBlockState(BlockPos.containing(at).below());
            for (int i = 0; i < 90; i++) {
                double a = r.nextDouble() * 6.28, s = 0.1 + r.nextDouble() * 0.5;
                boolean stone = i % 2 == 0 && !ground.isAir();
                level.addAlwaysVisibleParticle(
                        stone ? new BlockParticleOption(ParticleTypes.BLOCK, ground) : ParticleTypes.FLAME,
                        true,
                        at.x + Math.cos(a) * 0.8,
                        at.y + 0.3,
                        at.z + Math.sin(a) * 0.8,
                        Math.cos(a) * s,
                        0.15 + r.nextDouble() * 0.4,
                        Math.sin(a) * s);
            }
            level.playLocalSound(
                    at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 3, 0.7f, false);
            shake.run();
            return true;
        }
    }

    static void draw(List<One> all, RenderLevelStageEvent e, float age) {
        PoseStack pose = e.getPoseStack();
        Vec3 eye = e.getCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (One m : all) {
            Vec3 at = m.where(Mth.clamp((age - m.since) / FALL, 0, 1)).subtract(eye);
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotation(age * 0.3f + m.side));
            pose.mulPose(Axis.XP.rotation(age * 0.42f));
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            Cuboids c = new Cuboids(buffers.getBuffer(Cuboids.world()), pose);
            c.box("magma", -11, -11, -11, 22, 22, 22);
            c.box("blackstone", -13, -7, -8, 9, 13, 16);
            c.box("blackstone", 3, -4, -13, 9, 12, 13);
            c.box("basalt_side", -6, 5, -5, 14, 8, 12);
            pose.popPose();
        }
        buffers.endBatch(Cuboids.world());
    }

    /** After the water: light leaves no depth, water drawn later would cover it (D140). */
    static void tails(List<One> all, RenderLevelStageEvent e, float age) {
        PoseStack pose = e.getPoseStack();
        Vec3 eye = e.getCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer glow = buffers.getBuffer(Cuboids.shine());
        // a pack makes light much brighter: the stone would be a white spot
        float much = SkyStage.throughPack() ? 0.5f : 1;
        for (One m : all) {
            float t = Mth.clamp((age - m.since) / FALL, 0, 1);
            for (int i = 0; i < TAIL; i++) {
                float back = i / (float) TAIL, size = 1.7f * (1 - back) + 0.15f;
                Vec3 at = m.where(Math.max(0, t - back * 0.16f)).subtract(eye);
                glow(glow, pose.last(), at, size, 255, (int) (190 - 130 * back), (int) (90 * (1 - back)), (int)
                        (95 * much * (1 - back) * (1 - back)));
            }
        }
        buffers.endBatch(Cuboids.shine());
    }

    private static void glow(VertexConsumer to, PoseStack.Pose pose, Vec3 at, float s, int r, int g, int b, int a) {
        for (Direction d : Direction.values()) {
            Vector3f n = d.step(), u = new Vector3f(n.y, n.z, n.x), v = new Vector3f(n).cross(u);
            for (int i = 0; i < 4; i++) {
                float x = i == 0 || i == 3 ? -s : s, y = i < 2 ? -s : s;
                to.addVertex(
                                pose,
                                (float) at.x + n.x * s + u.x * x + v.x * y,
                                (float) at.y + n.y * s + u.y * x + v.y * y,
                                (float) at.z + n.z * s + u.z * x + v.z * y)
                        .setColor(r, g, b, a);
            }
        }
    }

    /** A dark disc over the sun, with a ring of fire. */
    static void blackSun(RenderLevelStageEvent e, float open) {
        var level = Minecraft.getInstance().level;
        PoseStack pose = new PoseStack();
        pose.mulPose(Axis.YP.rotationDegrees(-90));
        pose.mulPose(Axis.XP.rotationDegrees(level.getTimeOfDay(1) * 360));
        float r = 34, y = 99;
        var m = new Matrix4f(e.getModelViewMatrix()).mul(pose.last().pose());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        SkyStage.open();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, SUN);
        RenderSystem.setShaderColor(1, 1, 1, open);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m, -r, y, -r).setUv(0, 0);
        b.addVertex(m, r, y, -r).setUv(1, 0);
        b.addVertex(m, r, y, r).setUv(1, 1);
        b.addVertex(m, -r, y, r).setUv(0, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        SkyStage.close();
    }
}
