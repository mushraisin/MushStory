package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.play.Isle;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/**
 * Where wounds are treated (D98): the player on a piece of the ground they stand on, in the dark, and a moth that gives
 * light where the hand is. Made of the same things as {@link Night}.
 */
final class CareStage {
    /** In blocks: from the middle, from the ground, width, height; as seen from the front. */
    private static final double[][] BODY = {
        {-0.234, 1.406, 0.469, 0.469}, {-0.234, 0.703, 0.469, 0.703}, {-0.469, 0.703, 0.234, 0.703},
        {0.234, 0.703, 0.234, 0.703}, {-0.234, 0, 0.234, 0.703}, {0, 0, 0.234, 0.703}
    };
    /** Where the mouth is. */
    static final int MOUTH = 6;

    private static final int ABOVE = 1400;
    private static final Lamp COLD = far(0x3558C8, 1.5), FAINT = far(0x6C86B4, 0.36);

    private final PlayTools tools;
    private final NightSky sky = new NightSky();
    private HeroFigure figure;
    private IsleLook isle;
    private Moth moth;
    private Vec3 middle;
    private boolean wanted;
    private double clock, near;
    private float veil;
    private Vec3 aim = Vec3.ZERO;
    private long last;
    /** The part the moth is at and the one that is seen near, or -1. */
    private int at = -1, close = -1;

    private float look, down;

    CareStage(PlayTools tools) {
        this.tools = tools;
    }

    private static Lamp far(int color, double power) {
        return new Lamp(color, power, 40, Optional.empty(), 0.35, 0, false, 0);
    }

    void open() {
        wanted = true;
        at = close = -1;
        near = 0;
        MceSounds.play("night_in", 1.25f, 0.45f);
    }

    void leave() {
        wanted = false;
    }

    /** The place is there and can be seen. */
    boolean on() {
        return figure != null;
    }

    /** How much of it is seen. */
    float seen() {
        return on() ? 1 - veil : 0;
    }

    /** How far the camera has come to a wound, 0 to 1. */
    float near() {
        return (float) near;
    }

    void at(int part, int close) {
        if (part != at && moth != null) moth.leave(0.45);
        at = part;
        this.close = close;
    }

    private void make() {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        middle = new Vec3(Mth.floor(p.getX()) + 0.5, mc.level.getMaxBuildHeight() + ABOVE, Mth.floor(p.getZ()) + 0.5);
        isle = new IsleLook(Isle.cut(mc.level, p.position(), p.getYRot()));
        Optional<net.minecraft.resources.ResourceLocation> none = Optional.empty();
        figure = new HeroFigure(tools, new HeroCard(0, Hero.ME, "", "", none, none, none, null), false);
        sky.clear();
        aim = stands().add(0, 0.8, 0);
        moth = new Moth(tools, sky, stands().add(1.6, 2.4, 0.4));
        moth.leave(1);
    }

    void shut() {
        wanted = false;
        if (figure != null) {
            figure.gone();
            isle.close();
            moth.gone();
            sky.clear();
        }
        figure = null;
        veil = 0;
    }

    // --- places ---

    private Vec3 foot() {
        return middle.add(0, Math.sin(clock * 0.7) * 0.03, 0);
    }

    private Vec3 stands() {
        double a = Math.toRadians(isle.yaw);
        Vec3 s = isle.stands;
        return foot().add(s.x * Math.cos(a) + s.z * Math.sin(a), s.y, s.z * Math.cos(a) - s.x * Math.sin(a));
    }

    private Vec3 middle(int part) {
        if (part == MOUTH) return stands().add(0, 1.5, 0.25);
        double[] b = BODY[part];
        return stands().add(b[0] + b[2] / 2, b[1] + b[3] / 2, 0.12);
    }

    /** Left, top, right, bottom of a part on the screen. */
    float[] box(int part) {
        var w = Minecraft.getInstance().getWindow();
        Vec3 c = middle(part);
        double wide = part == MOUTH ? 0.12 : BODY[part][2] / 2, tall = part == MOUTH ? 0.06 : BODY[part][3] / 2;
        int width = w.getGuiScaledWidth(), height = w.getGuiScaledHeight();
        var a = tools.screen().of(width, height, c.add(-wide, tall, 0));
        var b = tools.screen().of(width, height, c.add(wide, -tall, 0));
        float x = width / 2f, y = height / 2f;
        return new float[] {a.x() + x, a.y() + y, b.x() + x, b.y() + y};
    }

    // --- time ---

    void step() {
        long now = net.minecraft.Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        boolean dark = wanted != on();
        veil = Mth.clamp(veil + (dark ? dt * 4 : -dt * 2.6f), 0, 1);
        if (veil >= 1 && dark) {
            if (wanted) make();
            else {
                shut();
                veil = 1;
            }
        }
        if (!on()) return;
        clock += dt;
        near = Mth.clamp(near + (close >= 0 ? dt : -dt) * 1.8, 0, 1);
        if (close >= 0) aim = aim.lerp(middle(close), near < 0.05 ? 1 : Math.min(1, dt * 7));
        boolean right = at < 0 || at == MOUTH || BODY[at][0] + BODY[at][2] / 2 > -0.01;
        Vec3 goal = at < 0
                ? stands().add(0.95, 1.5, 0.35)
                : middle(at)
                        .add(
                                (right ? 1 : -1) * (at < 2 || at == MOUTH ? 0.7 : 0.54),
                                at == 0 || at == MOUTH ? -0.1 : 0.16,
                                0.42);
        goal = goal.add(0.03 * Math.sin(clock * 0.9), 0.035 * Math.sin(clock * 1.7), 0);
        moth.size = (float) (0.72 - 0.3 * near); // small enough to leave the wound to be seen
        moth.step(dt, goal, new Vec3(0, 0.1, 0.35), right ? 104 : -104, 10);
        float side = at < 2 || at == MOUTH ? 0 : right ? -26 : 26,
                low = at < 0 || at == 0 || at == MOUTH ? 0 : at < 4 ? 20 : 34;
        look += (side - look) * Math.min(1, dt * 5);
        down += (low - down) * Math.min(1, dt * 5);
        figure.put(stands(), 0, look, down);
    }

    void camera(CameraPlacedEvent e) {
        if (!on()) return;
        double k = near * near * (3 - 2 * near), sway = Math.sin(clock * 0.4) * 0.06;
        Vec3 far = stands().add(0.55 + sway, 1.45, 4.7), here = stands().add(0.02, 0.72, 0);
        Vec3 eye = far.lerp(aim.add(0.22 + sway * 0.4, 0.16, 2.8), k);
        Vec3 to = here.lerp(aim.add(0, -0.2, 0), k).subtract(eye);
        e.put(eye, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float)
                -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
    }

    void fov(ViewportEvent.ComputeFov e) {
        if (on()) e.setFOV(40);
    }

    void fog(ViewportEvent.RenderFog e) {
        if (on()) NightSky.clear(e);
    }

    // --- drawing ---

    void veil(GuiGraphics g) {
        if (veil > 0.004) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF000000 | Tint.NIGHT_MENU_DARK.now(), veil));
    }

    void render(RenderLevelStageEvent e) {
        if (!on()) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) sky.sky(e.getCamera(), e.getModelViewMatrix());
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) things(e);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            isle.draw(see(e), e.getProjectionMatrix(), true);
            sky.motes(e.getCamera());
        }
    }

    private Matrix4f see(RenderLevelStageEvent e) {
        return new Matrix4f(e.getModelViewMatrix()).mul(place(e.getCamera().getPosition()));
    }

    /** From the piece to what is seen from there. */
    private Matrix4f place(Vec3 eye) {
        return new Matrix4f().translation(foot().subtract(eye).toVector3f()).rotateY(isle.yaw * Mth.DEG_TO_RAD);
    }

    private void things(RenderLevelStageEvent e) {
        Vec3 eye = e.getCamera().getPosition();
        var to = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = e.getPoseStack();
        isle.draw(see(e), e.getProjectionMatrix(), false);
        Vec3 o = foot().subtract(eye);
        pose.pushPose();
        pose.translate(o.x, o.y, o.z);
        pose.mulPose(Axis.YP.rotationDegrees(isle.yaw));
        isle.bodies(pose, to);
        pose.popPose();
        figure.draw(eye, pose, to, LightTexture.pack(IsleLook.DIM + 1, 0));
        lamps(eye);
        moth.draw(eye, pose, to);
        to.endBatch();
    }

    private void lamps(Vec3 eye) {
        var lights = tools.lights();
        lights.night(9);
        lights.faint("cold", middle.add(-5, 8, -7).subtract(eye).toVector3f(), COLD);
        lights.faint("faint", middle.add(2, 5, 8).subtract(eye).toVector3f(), FAINT);
        double a = Math.toRadians(isle.yaw);
        for (IsleLook.Glow g : isle.glows) {
            Vec3 s = g.at();
            Vec3 there = foot().add(s.x * Math.cos(a) + s.z * Math.sin(a), s.y, s.z * Math.cos(a) - s.x * Math.sin(a));
            lights.add(
                    g,
                    there.subtract(eye).toVector3f(),
                    g.lamp().with(g.lamp().power() * 0.5, g.lamp().color()),
                    isle.room(place(eye)));
        }
    }
}
