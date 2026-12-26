package dev.mce.client.play;

import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The two ends of the way from one hero to another, which are seen in the world itself (D91): the moth comes out of
 * one, and leaves the shoulder of the other while the camera goes into their eyes.
 */
final class Waking {
    /** How long the second end is, in seconds. */
    static final double IN = 3.0;

    private static final double STAYS = 0.9, TURNS = 1.3;

    private final Moth moth;
    private final NightSky sky;
    private final boolean leaves;
    private final CameraType was;
    private double time;

    /** @param leaves it comes out of the player; else it has just come to them */
    Waking(PlayTools tools, NightSky sky, LocalPlayer p, boolean leaves) {
        this.sky = sky;
        this.leaves = leaves;
        sky.clear();
        var options = Minecraft.getInstance().options;
        was = options.getCameraType();
        if (leaves) {
            moth = new Moth(
                    tools, sky, p.getEyePosition().add(ahead(p).scale(0.5)).add(0, -0.7, 0));
            moth.leave(0.9);
        } else {
            moth = new Moth(tools, sky, shoulder(p));
            options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    private static Vec3 ahead(LocalPlayer p) {
        return Vec3.directionFromRotation(0, p.getYRot());
    }

    private static Vec3 side(LocalPlayer p) {
        Vec3 a = ahead(p);
        return new Vec3(-a.z, 0, a.x);
    }

    private static Vec3 shoulder(LocalPlayer p) {
        return p.position().add(0, p.getBbHeight() - 0.1, 0).add(side(p).scale(p.getBbWidth() / 2 + 0.35));
    }

    void step(LocalPlayer p, float dt) {
        time += dt;
        if (leaves) {
            Vec3 goal = p.getEyePosition().add(ahead(p).scale(2.3)).add(0, 0.25, 0);
            moth.step(dt, goal, side(p).scale(0.6), p.getYRot() + 60, 14);
            return;
        }
        Vec3 goal = shoulder(p);
        if (time > STAYS) {
            if (moth.there() && moth.power >= 1) moth.leave(1.6);
            goal = goal.add(ahead(p).scale(3.5)).add(0, 2.2, 0);
        }
        moth.power = (float) Mth.clamp((2.4 - time) / 0.8, 0, 1);
        moth.step(dt, goal, Vec3.ZERO, p.getYRot() + 70, 14);
    }

    /** Over the shoulder, then into the head. */
    void camera(CameraPlacedEvent e, LocalPlayer p) {
        if (leaves) return;
        float yaw = p.getViewYRot(e.partial()), pitch = p.getViewXRot(e.partial());
        Vec3 eye = p.getEyePosition(e.partial());
        double tall = p.getBbHeight() / 1.8;
        double k = Mth.clamp((time - TURNS) / (IN - TURNS), 0, 1), s = k * k * k * (k * (k * 6 - 15) + 10);
        Vec3 far = eye.add(ahead(p).scale((-2.9 + time * 0.12) * Math.max(0.6, tall)))
                .add(side(p).scale(0.95 * Math.max(0.6, tall)))
                .add(0, 0.35 * tall, 0);
        var hit = p.level().clip(new ClipContext(eye, far, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.MISS) far = eye.lerp(hit.getLocation(), 0.85);
        // past the head, not through it: it goes to the side only at the end
        double along = Math.min(1, s / 0.86), aside = Mth.clamp((s - 0.86) / 0.14, 0, 1);
        Vec3 beside = eye.add(side(p).scale(Math.min(0.5 * Math.max(0.6, tall), far.distanceTo(eye) * 0.4)));
        if (along >= 1) Minecraft.getInstance().options.setCameraType(was);
        e.put(far.lerp(beside, along).lerp(eye, aside), yaw, pitch);
    }

    void render(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            var to = Minecraft.getInstance().renderBuffers().bufferSource();
            moth.draw(e.getCamera().getPosition(), e.getPoseStack(), to);
            to.endBatch();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) sky.motes(e.getCamera());
    }

    void close() {
        moth.gone();
        sky.clear();
        Minecraft.getInstance().options.setCameraType(was);
    }
}
