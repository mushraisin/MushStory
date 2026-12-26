package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Inner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Short visions of fear (D115): a shadow that runs by, fingers at the edge of the view, light that fails. */
final class Frights {
    private static final ResourceLocation HAND =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/fright_hand.png");
    private static final int WIDE = 64, ROW = 28;
    /** Where the fingers are below each other. */
    private static final int[] FINGERS = {0, 14, 30, 43};
    /** In ticks: fingers come, hold on, go. */
    private static final int COME = 14, HOLD = 34, GO = 8;

    private final PlayTools tools;
    private final RandomSource random = RandomSource.create();
    private HeroFigure runs;
    private Vec3 at = Vec3.ZERO, was = Vec3.ZERO, step = Vec3.ZERO;
    private int left, hand = -1, flicker, seed;
    private boolean right;
    private float high, dark, darkWas;

    Frights(PlayTools tools) {
        this.tools = tools;
    }

    /** Somebody runs from one side of the view to the other, some way off. */
    void shadow(LocalPlayer p, Inner.Vision v) {
        int side = random.nextBoolean() ? 1 : -1;
        for (int i = 0; i < 12; i++) {
            double far = 8 + random.nextDouble() * 6;
            Vec3 from = beside(p, side * 62, far), to = beside(p, -side * 50, far * (0.8 + random.nextDouble() * 0.4));
            Vec3 on = Ghosts.floor(p.level(), from), end = Ghosts.floor(p.level(), to);
            Vec3 middle = Ghosts.floor(p.level(), from.lerp(to, 0.5));
            if (on == null || end == null || middle == null || !Ghosts.clear(p, middle.add(0, 1.4, 0))) continue;
            stop();
            JsonObject o = new JsonObject();
            o.addProperty("hero", v.npc().map(Object::toString).orElse(Hero.ME));
            runs = new HeroFigure(tools, HeroCard.of(o, 0, tools.text()));
            at = was = on;
            left = (int) Math.ceil(on.distanceTo(end) / 0.75);
            step = end.subtract(on).multiply(1, 0, 1).scale(1.0 / left);
            return;
        }
    }

    private static Vec3 beside(LocalPlayer p, float turn, double far) {
        return p.position()
                .add(Vec3.directionFromRotation(0, p.getYRot() + turn).scale(far));
    }

    void hands() {
        hand = 0;
        right = random.nextBoolean();
        high = 0.2f + random.nextFloat() * 0.4f;
        seed = random.nextInt(1000);
    }

    void flicker() {
        flicker = 16 + random.nextInt(22);
    }

    void tick(LocalPlayer p) {
        if (hand >= 0 && ++hand > COME + HOLD + GO) hand = -1;
        darkWas = dark;
        float to = 0;
        if (flicker > 0) {
            flicker--;
            to = random.nextFloat() < 0.55f ? 0.55f + random.nextFloat() * 0.35f : 0;
            if (flicker % 5 == 0)
                MceSounds.play(SoundEvents.REDSTONE_TORCH_BURNOUT, 0.5f + random.nextFloat() * 0.3f, 0.16f);
        }
        dark = flicker == 0 ? dark * 0.4f : to;
        if (runs == null) return;
        was = at;
        Vec3 next = at.add(step), on = Ghosts.floor(p.level(), next);
        if (--left <= 0 || on == null || Math.abs(on.y - at.y) > 1.6) {
            stop();
            return;
        }
        at = on;
        runs.body.walkAnimation.update(0.95f, 1);
        p.level().addParticle(ParticleTypes.SMOKE, at.x, at.y + random.nextDouble() * 1.6, at.z, 0, 0.01, 0);
        if (left % 5 == 0) {
            var sound = p.level()
                    .getBlockState(net.minecraft.core.BlockPos.containing(at).below());
            p.level()
                    .playLocalSound(
                            at.x,
                            at.y,
                            at.z,
                            sound.getSoundType(p.level(), p.blockPosition(), p).getStepSound(),
                            net.minecraft.sounds.SoundSource.AMBIENT,
                            0.5f,
                            1.1f,
                            false);
        }
    }

    private void stop() {
        if (runs != null) runs.gone();
        runs = null;
    }

    void reset() {
        stop();
        hand = -1;
        flicker = 0;
        dark = darkWas = 0;
    }

    void world(RenderLevelStageEvent e) {
        if (runs == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        float yaw = (float) Math.toDegrees(Mth.atan2(-step.x, step.z));
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        runs.put(was.lerp(at, partial), yaw, yaw, 12);
        runs.draw(e.getCamera().getPosition(), e.getPoseStack(), buffers, 0);
        buffers.endBatch();
    }

    void draw(GuiGraphics g, float partial) {
        float d = Mth.lerp(partial, darkWas, dark);
        if (d > 0.02f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF020204, d));
        if (hand < 0) return;
        float now = hand + partial;
        float in = Mth.clamp(now / COME, 0, 1), out = Mth.clamp((now - COME - HOLD) / GO, 0, 1);
        in = 1 - (1 - in) * (1 - in);
        int y = (int) (g.guiHeight() / 2 * high), edge = (g.guiWidth() + 1) / 2;
        g.pose().pushPose();
        g.pose().scale(2, 2, 1);
        // each finger comes by itself and is not quite still
        for (int i = 0; i < 4; i++) {
            float late = Mth.clamp(in * 1.35f - i * 0.1f, 0, 1) * (1 - out * out);
            int twitch = Relief.noise(seed + i, (int) (now / 4)) > 0.86 ? 1 : 0;
            int shown = Math.round(WIDE * late) - twitch, v = i * ROW, on = y + FINGERS[i];
            if (shown <= 0) continue;
            if (right) g.blit(HAND, edge - shown, on, shown, ROW, WIDE, v, -shown, ROW, WIDE, ROW * 4);
            else g.blit(HAND, 0, on, shown, ROW, WIDE - shown, v, shown, ROW, WIDE, ROW * 4);
        }
        g.pose().popPose();
    }
}
