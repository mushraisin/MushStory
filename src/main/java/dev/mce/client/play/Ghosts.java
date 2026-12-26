package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.client.MceSounds;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Inner;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Who is not there (D94): eyes in dark places and somebody who stands and looks. Gone when looked at. */
final class Ghosts {
    private static final double CLOSE = 5;

    /** A pair of eyes. */
    private static final class Eyes {
        final Vec3 at;
        final int from, seed;
        int seen, gone = -1;

        Eyes(Vec3 at, int from, int seed) {
            this.at = at;
            this.from = from;
            this.seed = seed;
        }
    }

    private final PlayTools tools;
    private final RandomSource random = RandomSource.create();
    private final List<Eyes> eyes = new ArrayList<>();
    private HeroFigure who;
    private boolean double_, close;
    private Vec3 stands = Vec3.ZERO;
    private int age, came, seen;

    Ghosts(PlayTools tools) {
        this.tools = tools;
    }

    void eyes(LocalPlayer p, double much) {
        int n = 1 + random.nextInt(1 + (int) (much * 3));
        for (int i = 0; i < n; i++) {
            Vec3 at = place(p, 12, 48, 7, 17, true);
            if (at == null) continue;
            eyes.add(new Eyes(at.add(0, 0.7 + random.nextFloat() * 1.1, 0), age + i * 9, random.nextInt(1000)));
        }
    }

    void figure(LocalPlayer p, Inner.Vision v) {
        appear(p, v, place(p, 20, 44, 9, 16, false));
    }

    /** Right behind the player; gone a moment after they have turned round. */
    void behind(LocalPlayer p, Inner.Vision v) {
        Vec3 way = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 at = floor(p.level(), p.position().subtract(way.scale(1.7)));
        if (at == null || Math.abs(at.y - p.getY()) > 0.6) return;
        appear(p, v, at);
        close = who != null;
    }

    private void appear(LocalPlayer p, Inner.Vision v, Vec3 at) {
        if (at == null) return;
        leave();
        close = false;
        JsonObject o = new JsonObject();
        o.addProperty("hero", v.npc().map(Object::toString).orElse(Hero.ME));
        double_ = v.npc().isEmpty();
        who = new HeroFigure(tools, HeroCard.of(o, 0, tools.text()));
        stands = at;
        came = age;
        seen = 0;
    }

    /** Somewhere to stand, so many degrees beside the look and so far away; null when there is nothing. */
    private Vec3 place(LocalPlayer p, float from, float to, double near, double far, boolean dark) {
        Level level = p.level();
        for (int i = 0; i < 80; i++) {
            float turn = (from + random.nextFloat() * (to - from)) * (random.nextBoolean() ? 1 : -1);
            Vec3 way = Vec3.directionFromRotation(0, p.getYRot() + turn);
            Vec3 at = p.position().add(way.scale(near + random.nextDouble() * (far - near)));
            BlockPos ground = ground(level, at);
            if (ground == null || dark && light(level, ground.above()) > 6) continue;
            Vec3 feet = new Vec3(at.x, ground.getY(), at.z);
            if (clear(p, feet.add(0, 1.4, 0))) return feet;
        }
        return null;
    }

    private static BlockPos ground(Level level, Vec3 at) {
        BlockPos.MutableBlockPos b = BlockPos.containing(at).above(4).mutable();
        for (int i = 0; i < 11; i++, b.move(0, -1, 0)) {
            boolean room = level.getBlockState(b).getCollisionShape(level, b).isEmpty()
                    && level.getBlockState(b.above())
                            .getCollisionShape(level, b.above())
                            .isEmpty();
            BlockPos under = b.below();
            if (room && level.getBlockState(under).isFaceSturdy(level, under, net.minecraft.core.Direction.UP))
                return b.immutable();
        }
        return null;
    }

    private static int light(Level level, BlockPos at) {
        float day = Mth.clamp(Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI) * 2 + 0.5f, 0, 1);
        return Math.max(level.getBrightness(LightLayer.BLOCK, at), (int)
                (level.getBrightness(LightLayer.SKY, at) - 11 * (1 - day)));
    }

    /** The ground there, or null. */
    static Vec3 floor(Level level, Vec3 at) {
        BlockPos b = ground(level, at);
        return b == null ? null : new Vec3(at.x, b.getY(), at.z);
    }

    static boolean clear(LocalPlayer p, Vec3 to) {
        return p.level()
                        .clip(new ClipContext(
                                p.getEyePosition(), to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p))
                        .getType()
                == HitResult.Type.MISS;
    }

    /** Degrees between the look of the player and a place. */
    private static double aside(LocalPlayer p, Vec3 at) {
        Vec3 to = at.subtract(p.getEyePosition()).normalize();
        return Math.toDegrees(Math.acos(Mth.clamp(p.getLookAngle().dot(to), -1, 1)));
    }

    void tick(LocalPlayer p) {
        age++;
        for (Eyes e : eyes) {
            e.seen = aside(p, e.at) < 7 ? e.seen + 1 : 0;
            boolean over = e.seen > 9 || age - e.from > 150 || e.at.distanceTo(p.position()) < CLOSE;
            if (e.gone < 0 && over) e.gone = age;
        }
        eyes.removeIf(e -> e.gone >= 0 && age - e.gone > 6);
        if (who == null) return;
        Vec3 head = stands.add(0, 1.5, 0);
        double side = aside(p, head), far = stands.distanceTo(p.position());
        if (close) {
            if (side < 55 && seen++ == 0) MceSounds.play("scare", 0.8f, 0.8f);
            if (seen > 7 || far > 7 || age - came > 400) vanish(p);
            return;
        }
        seen = side < 10 ? seen + 1 : 0;
        if (seen > 14 || far < CLOSE - 1 || age - came > 260) {
            vanish(p);
            return;
        }
        // while nobody looks it comes closer
        if (side > 58 && far > CLOSE + 3 && (age - came) % 25 == 24) {
            Vec3 at = stands.add(p.position().subtract(stands).normalize().scale(2.5));
            BlockPos on = ground(p.level(), at);
            if (on != null) stands = new Vec3(at.x, on.getY(), at.z);
        }
    }

    private void vanish(LocalPlayer p) {
        for (int i = 0; i < 46; i++)
            p.level()
                    .addParticle(
                            i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                            stands.x + random.triangle(0, 0.35),
                            stands.y + random.nextDouble() * 1.8,
                            stands.z + random.triangle(0, 0.35),
                            random.triangle(0, 0.03),
                            0.01,
                            random.triangle(0, 0.03));
        p.level()
                .playLocalSound(
                        stands.x,
                        stands.y,
                        stands.z,
                        MceSounds.of("fear_gone"),
                        net.minecraft.sounds.SoundSource.AMBIENT,
                        1.4f,
                        1,
                        false);
        leave();
    }

    private void leave() {
        if (who != null) who.gone();
        who = null;
    }

    void reset() {
        eyes.clear();
        leave();
    }

    void world(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        var buffers = mc.renderBuffers().bufferSource();
        Vec3 eye = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && who != null) {
            Vec3 to = eye.subtract(stands);
            float yaw = (float) Math.toDegrees(Mth.atan2(-to.x, to.z));
            float down = (float) -Math.toDegrees(Mth.atan2(to.y - 1.6, to.horizontalDistance()));
            who.put(stands, yaw, yaw, down);
            BlockPos at = BlockPos.containing(stands.add(0, 1, 0));
            who.draw(eye, e.getPoseStack(), buffers, double_ ? 0 : LevelRenderer.getLightColor(mc.level, at));
            buffers.endBatch();
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (eyes.isEmpty() && (who == null || !double_)) return;
        VertexConsumer c = buffers.getBuffer(RenderType.debugQuads());
        for (Eyes one : eyes) {
            float now = age + partial, in = Mth.clamp((now - one.from) / 12, 0, 1);
            float out = one.gone < 0 ? 1 : 1 - Mth.clamp((now - one.gone) / 5, 0, 1);
            boolean shut = (age + one.seed) % 73 < 4;
            if (!shut) pair(c, e.getPoseStack(), e.getCamera(), one.at, 0.13f, 0xF4EFC0, in * out);
        }
        if (who != null && double_) {
            Vec3 way = eye.subtract(stands).multiply(1, 0, 1).normalize();
            Vec3 head = stands.add(0, 1.62, 0).add(way.scale(0.3));
            pair(c, e.getPoseStack(), e.getCamera(), head, 0.125f, 0xFFFFFF, Mth.clamp((age - came) / 10f, 0, 1));
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    /** Two dots of light. */
    static void pair(VertexConsumer c, PoseStack pose, Camera cam, Vec3 at, float size, int rgb, float a) {
        if (a < 0.02f) return;
        Vec3 left = new Vec3(cam.getLeftVector()), up = new Vec3(cam.getUpVector());
        Vec3 from = at.subtract(cam.getPosition());
        for (int s = -1; s <= 1; s += 2) {
            Vec3 m = from.add(left.scale(s * size));
            quad(c, pose, m, left.scale(size * 0.5), up.scale(size * 0.3), rgb, a);
        }
    }

    private static void quad(VertexConsumer c, PoseStack pose, Vec3 m, Vec3 x, Vec3 y, int rgb, float a) {
        int color = (int) (a * 255) << 24 | rgb;
        var p = pose.last();
        for (Vec3 v : new Vec3[] {
            m.add(x).add(y),
            m.add(x).subtract(y),
            m.subtract(x).subtract(y),
            m.subtract(x).add(y)
        }) c.addVertex(p, (float) v.x, (float) v.y, (float) v.z).setColor(color);
    }
}
