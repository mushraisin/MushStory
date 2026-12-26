package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.data.model.Lamp;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * A place without a world (D91): those who can be played stand each on a piece of where they are, and the only light is
 * a moth that flies to the one the player looks at. Lamps and fires around that one wake up.
 */
final class Night {
    /** One of those who stand here. */
    static final class Place {
        final int index;
        final HeroFigure figure;
        final IsleLook isle;
        float turn, high, wake;
        boolean near;
        double angle;

        Place(int index, HeroFigure figure, IsleLook isle) {
            this.index = index;
            this.figure = figure;
            this.isle = isle;
        }
    }

    /** So high nothing of the world is seen. */
    private static final int ABOVE = 1400;

    private static final double SPREAD = Math.toRadians(76), APART = 5.6, BACK = 8.8, FLY = 0.85;
    private static final float[] HIGH = {0, 0.8f, -0.45f, 1.1f, 0.3f, -0.7f, 0.9f, 0};
    /** From behind everything, so that each has an edge, and a little from the front. */
    private static final Lamp COLD = far(0x3558C8, 1.5), FAINT = far(0x4A6690, 0.28);

    final List<Place> all;
    private final PlayTools tools;
    private final Moth moth;
    private final Vec3 middle;
    private final double ring;
    private int at;
    private double angle, high, push;
    private boolean pushes;
    private double clock;

    private static Lamp far(int color, double power) {
        return new Lamp(color, power, 40, Optional.empty(), 0.35, 0, false, 0);
    }

    Night(PlayTools tools, NightSky sky, List<Place> all, int first) {
        this.tools = tools;
        this.all = all;
        Minecraft mc = Minecraft.getInstance();
        Vec3 p = mc.player.position();
        middle = new Vec3(Mth.floor(p.x) + 0.5, mc.level.getMaxBuildHeight() + ABOVE, Mth.floor(p.z) + 0.5);
        double each = Math.min(SPREAD, Math.PI * 2 / Math.max(1, all.size()));
        ring = Math.max(4.5, APART / 2 / Math.sin(each / 2));
        for (int i = 0; i < all.size(); i++) {
            Place o = all.get(i);
            o.angle = (i - (all.size() - 1) / 2.0) * each;
            o.high = HIGH[i % HIGH.length];
            o.turn = i % 2 == 0 ? 0.20f : -0.16f;
        }
        at = first;
        angle = all.get(at).angle;
        high = all.get(at).high;
        sky.clear();
        moth = new Moth(
                tools, sky, beside(all.get(at)).add(out(angle).scale(2.4)).add(0, 1.4, 0));
        moth.leave(1.1);
    }

    /** Everything above this belongs to the night. */
    static double floor() {
        return Minecraft.getInstance().level.getMaxBuildHeight() + ABOVE / 2.0;
    }

    int chosen() {
        return all.get(at).index;
    }

    boolean settled() {
        return moth.there();
    }

    void to(int place) {
        if (place == at || place < 0 || place >= all.size()) return;
        at = place;
        moth.leave(FLY);
    }

    int place() {
        return at;
    }

    /**
     * The one who was chosen is seen near; the moth sits down on them.
     *
     * @return how long they do something then, in seconds
     */
    double push() {
        pushes = true;
        moth.leave(0.8);
        return all.get(at).figure.taken();
    }

    double pushed() {
        return push;
    }

    // --- where everything is ---

    private static Vec3 out(double angle) {
        return new Vec3(Math.sin(angle), 0, Math.cos(angle));
    }

    /** To the right of the one who looks at somebody at this angle. */
    private static Vec3 right(double angle) {
        return new Vec3(Math.cos(angle), 0, -Math.sin(angle));
    }

    private Vec3 foot(Place p) {
        double bob = Math.sin(clock * 0.7 + p.angle * 5) * 0.05;
        return middle.add(out(p.angle).scale(ring)).add(0, p.high + bob, 0);
    }

    private float yaw(Place p) {
        return (float) Math.toDegrees(-p.angle) + p.turn * Mth.RAD_TO_DEG;
    }

    private Vec3 stands(Place p) {
        double a = -Math.toRadians(isleYaw(p));
        Vec3 s = p.isle.stands;
        return foot(p).add(s.x * Math.cos(a) + s.z * Math.sin(a), s.y, s.z * Math.cos(a) - s.x * Math.sin(a));
    }

    /** How far the piece is turned so that its hero looks out of the ring. */
    private float isleYaw(Place p) {
        return yaw(p) - p.isle.yaw;
    }

    private Vec3 beside(Place p) {
        double tall = p.figure.body.getBbHeight();
        Vec3 head = stands(p).add(0, tall, 0);
        double wide = p.figure.body.getBbWidth() / 2;
        // near the shoulder, never before the face
        if (pushes)
            return head.add(right(p.angle).scale(wide + 0.5))
                    .add(out(p.angle).scale(0.4))
                    .add(0, -0.05, 0);
        double t = clock;
        return head.add(right(p.angle).scale(wide + 0.62 + 0.09 * Math.sin(t * 0.9)))
                .add(out(p.angle).scale(0.45 + 0.08 * Math.cos(t * 1.1)))
                .add(0, 0.42 + 0.09 * Math.sin(t * 1.7), 0);
    }

    void step(float dt) {
        clock += dt;
        Place p = all.get(at);
        double turn = Mth.wrapDegrees(Math.toDegrees(p.angle - angle)) * Mth.DEG_TO_RAD;
        double soft = 1 - Math.exp(-dt * 3.4);
        angle += turn * soft;
        high += (p.high - high) * soft;
        if (pushes) push = Math.min(1, push + dt / 1.5);
        Vec3 goal = beside(p);
        double far = moth.at().distanceTo(goal);
        moth.step(
                dt,
                goal,
                out(angle).scale(Math.min(1.5, far * 0.3)).add(0, Math.min(1.1, far * 0.25), 0),
                yaw(p) + 118,
                pushes ? 40 : 14);
        double k = moth.part();
        for (Place o : all) {
            boolean awake = o == p && k > 0.55;
            o.wake = Mth.clamp(o.wake + (awake ? dt * 1.6f : -dt * 2.2f), 0, 1);
            if (awake != o.near && !pushes) o.figure.near(o.near = awake);
            Vec3 eye = stands(o).add(0, o.figure.body.getEyeHeight(), 0),
                    d = moth.at().subtract(eye);
            float yaw = yaw(o), side = (float) Math.toDegrees(Math.atan2(-d.x, d.z)) - yaw;
            float look = o == p ? Mth.clamp(Mth.wrapDegrees(side), -38, 38) * (pushes ? 1 - (float) push : 0.6f) : 0;
            float down = o == p ? -10 * (1 - (float) push) : 14; // the others look before themselves
            o.figure.put(stands(o), yaw, yaw + look * (float) k, down);
        }
    }

    void camera(CameraPlacedEvent e) {
        Place p = all.get(at);
        Vec3 face = stands(p).add(0, p.figure.body.getEyeHeight() - 0.05, 0);
        double near = 2.4 + p.figure.body.getBbHeight() * 0.6;
        double sway = Math.sin(clock * 0.4) * 0.12;
        Vec3 far = middle.add(out(angle).scale(ring + BACK))
                .add(right(angle).scale(0.9 + sway))
                .add(0, high + 3.1, 0);
        Vec3 aim =
                middle.add(out(angle).scale(ring)).add(right(angle).scale(0.2)).add(0, high + 0.12, 0);
        double k = push * push * (3 - 2 * push);
        Vec3 eye = far.lerp(
                face.add(out(angle).scale(near)).add(right(angle).scale(0.5)).add(0, 0.15, 0), k);
        Vec3 look = aim.lerp(face, Math.min(1, k * 1.25)).subtract(eye);
        e.put(eye, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float)
                -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
    }

    // --- drawing ---

    void render(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) moth.sky.sky(e.getCamera(), e.getModelViewMatrix());
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) things(e);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            for (Place p : all) p.isle.draw(see(e, p), e.getProjectionMatrix(), true);
            moth.sky.motes(e.getCamera());
        }
    }

    private Matrix4f see(RenderLevelStageEvent e, Place p) {
        return new Matrix4f(e.getModelViewMatrix()).mul(place(e.getCamera().getPosition(), p));
    }

    /** From its piece to what is seen from there. */
    private Matrix4f place(Vec3 eye, Place p) {
        return new Matrix4f().translation(foot(p).subtract(eye).toVector3f()).rotateY(-isleYaw(p) * Mth.DEG_TO_RAD);
    }

    private void things(RenderLevelStageEvent e) {
        Vec3 eye = e.getCamera().getPosition();
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = e.getPoseStack();
        int light = LightTexture.pack(IsleLook.DIM, 0);
        for (Place p : all) {
            p.isle.draw(see(e, p), e.getProjectionMatrix(), false);
            Vec3 at = foot(p).subtract(eye);
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-isleYaw(p)));
            p.isle.bodies(pose, to);
            pose.popPose();
            p.figure.draw(eye, pose, to, light);
        }
        lamps(eye);
        moth.draw(eye, pose, to);
        to.endBatch();
    }

    private void lamps(Vec3 eye) {
        var lights = tools.lights();
        lights.night(9);
        Vec3 behind = middle.subtract(out(angle).scale(ring + 7))
                .subtract(right(angle).scale(5))
                .add(0, high + 8, 0);
        lights.faint("cold", behind.subtract(eye).toVector3f(), COLD);
        Vec3 before = middle.add(out(angle).scale(ring + BACK)).add(0, high + 6, 0);
        lights.faint("faint", before.subtract(eye).toVector3f(), FAINT);
        for (Place p : all) {
            double a = -Math.toRadians(isleYaw(p));
            for (IsleLook.Glow g : p.isle.glows) {
                Vec3 s = g.at();
                Vec3 at =
                        foot(p).add(s.x * Math.cos(a) + s.z * Math.sin(a), s.y, s.z * Math.cos(a) - s.x * Math.sin(a));
                double power = g.lamp().power() * (0.10 + 0.90 * p.wake);
                lights.add(
                        g,
                        at.subtract(eye).toVector3f(),
                        g.lamp().with(power, g.lamp().color()),
                        p.isle.room(place(eye, p)));
            }
        }
    }

    void close() {
        all.forEach(p -> {
            p.figure.gone();
            p.isle.close();
        });
        moth.gone();
        moth.sky.clear();
    }
}
