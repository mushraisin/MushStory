package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Blocks on their way to their place (D90), or away from it (D280). */
final class BuildView extends PlayView {
    /** As long as the server waits before it puts them. */
    private static final int FLY = dev.mce.runtime.terrain.Flying.TICKS;
    /** How long one is seen that goes away. */
    private static final int LEAVE = 24;

    /** @param leaves it was there and goes that way, else it comes from there */
    private record Flying(BlockPos at, BlockState state, Vec3 from, float turn, int since, boolean leaves) {
        float part(float now) {
            return Math.min(1, (now - since) / (leaves ? LEAVE : FLY));
        }
    }

    private final List<Flying> all = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    private int age;
    /** The author looks at it in the picture. */
    private final BuildShow look = new BuildShow(this);

    @Override
    void on(JsonObject o) {
        if (o.has("look")) {
            look.on(o);
            return;
        }
        var level = Minecraft.getInstance().level;
        if (o.has("puff")) {
            JsonArray b = o.getAsJsonArray("puff");
            Vec3 low = new Vec3(
                    b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble());
            Vec3 size = new Vec3(
                            b.get(3).getAsDouble(),
                            b.get(4).getAsDouble(),
                            b.get(5).getAsDouble())
                    .subtract(low);
            for (int i = 0; i < 260; i++)
                level.addParticle(
                        ParticleTypes.CLOUD,
                        low.x + size.x * random.nextDouble(),
                        low.y + size.y * random.nextDouble(),
                        low.z + size.z * random.nextDouble(),
                        random.triangle(0, 0.08),
                        random.triangle(0.03, 0.05),
                        random.triangle(0, 0.08));
            return;
        }
        if (!o.has("blocks")) return;
        String how = o.get("how").getAsString();
        JsonArray b = o.getAsJsonArray("blocks");
        for (int i = 0; i + 3 < b.size(); i += 4) {
            BlockPos at = new BlockPos(
                    b.get(i).getAsInt(), b.get(i + 1).getAsInt(), b.get(i + 2).getAsInt());
            int id = b.get(i + 3).getAsInt();
            if (id < 0) leaves(at, Block.stateById(-id), how);
            else comes(at, Block.stateById(id), how);
        }
        if (b.isEmpty()) return;
        BlockState some = Block.stateById(Math.abs(b.get(3).getAsInt()));
        var sound = some.getSoundType();
        level.playLocalSound(
                b.get(0).getAsInt(),
                b.get(1).getAsInt(),
                b.get(2).getAsInt(),
                sound.getPlaceSound(),
                SoundSource.BLOCKS,
                0.7f,
                0.7f + random.nextFloat() * 0.4f,
                false);
    }

    private Vec3 from(String how) {
        double side = random.triangle(0, 1.2), other = random.triangle(0, 1.2);
        return switch (how) {
            case "fall" -> new Vec3(side * 0.3, 7 + random.nextDouble() * 3, other * 0.3);
            case "rise" -> new Vec3(side * 0.5, -2.2, other * 0.5);
            case "climb" -> new Vec3(side * 0.6, -7 - random.nextDouble() * 3, other * 0.6);
            default -> new Vec3(side * 3, 2 + random.nextDouble() * 2.5, other * 3);
        };
    }

    void comes(BlockPos at, BlockState s, String how) {
        all.add(new Flying(at, s, from(how), (float) random.triangle(0, 140), age, false));
    }

    /** What was there goes: down into the ground, up, or to all sides. */
    void leaves(BlockPos at, BlockState was, String how) {
        if (random.nextInt(3) == 0) crumble(at, was);
        double side = random.triangle(0, 1), other = random.triangle(0, 1);
        Vec3 to = switch (how) {
            case "sink", "fall" -> new Vec3(side, -18 - 6 * random.nextDouble(), other);
            case "rise" -> new Vec3(side * 2.5, 9 + 6 * random.nextDouble(), other * 2.5);
            default -> new Vec3(side * 7, 3 + 4 * random.nextDouble(), other * 7);
        };
        all.add(new Flying(at, was, to, (float) random.triangle(0, 260), age, true));
    }

    private void crumble(BlockPos at, BlockState was) {
        if (was.isAir()) return;
        for (int i = 0; i < 5; i++)
            Minecraft.getInstance()
                    .level
                    .addParticle(
                            new BlockParticleOption(ParticleTypes.BLOCK, was),
                            at.getX() + random.nextDouble(),
                            at.getY() + random.nextDouble(),
                            at.getZ() + random.nextDouble(),
                            0,
                            0,
                            0);
    }

    @Override
    void off(JsonObject o) {
        if (o != null && o.has("look")) look.off();
    }

    @Override
    void reset() {
        look.off();
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        look.tick(p);
        all.removeIf(f -> age - f.since > (f.leaves ? LEAVE : FLY + 1));
    }

    /** The brighter of its place and of where it flies to or from: inside a wall it is always dark. */
    private static int light(Level level, Flying f) {
        int a = LevelRenderer.getLightColor(level, f.at);
        int b = LevelRenderer.getLightColor(level, f.at.offset(Mth.floor(f.from.x), Math.max(1, Mth.floor(f.from.y)), Mth.floor(f.from.z)));
        return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (all.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        var pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (Flying f : all) {
            if (f.state.getRenderShape() != RenderShape.MODEL) continue;
            float t = f.part(age + partial), away = f.leaves ? t * t : (1 - t) * (1 - t);
            float size = f.leaves ? f.from.y < 0 ? 1 : Math.min(1, 2.4f * (1 - t)) : Math.min(1, 0.35f + t * 0.8f);
            pose.pushPose();
            pose.translate(
                    f.at.getX() + 0.5 - eye.x + f.from.x * away,
                    f.at.getY() + 0.5 - eye.y + f.from.y * away,
                    f.at.getZ() + 0.5 - eye.z + f.from.z * away);
            pose.mulPose(Axis.YP.rotationDegrees(f.turn * away));
            pose.mulPose(Axis.XP.rotationDegrees(f.turn * 0.6f * away));
            pose.scale(size, size, size);
            pose.translate(-0.5, -0.5, -0.5);
            mc.getBlockRenderer()
                    .renderSingleBlock(
                            f.state,
                            pose,
                            buffers,
                            light(mc.level, f),
                            OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
