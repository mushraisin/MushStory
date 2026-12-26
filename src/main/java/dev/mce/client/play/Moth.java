package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.MceServices;
import dev.mce.client.anim.OwnMove;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.npc.NpcEntity;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The glass moth that leads from one hero to another (D91): it flies where it is told, gives light and leaves dust. */
final class Moth {
    /** What it throws on things is nearly white, so faces keep their colour; what hangs in the air is blue. */
    private static final Lamp LIGHT = lamp(0xA9D9FF, 1.35, 7, 0), GLOW = lamp(0x3FA0FF, 0.9, 5, 1.0);

    private static final float LEAN = 18 * Mth.DEG_TO_RAD;

    private final PlayTools tools;
    private final NpcEntity body;
    final NightSky sky;
    private Vec3 at, from, went = Vec3.ZERO;
    private double way = 1, lasts = 1;
    /** How strong it is, 0 is gone. */
    float power = 1;
    /** How big it is beside what it usually is. */
    float size = 1;

    static Lamp lamp(int color, double power, double range, double haze) {
        return new Lamp(color, power, range, Optional.empty(), 0.35, haze, haze == 0, 0);
    }

    Moth(PlayTools tools, NightSky sky, Vec3 at) {
        this.tools = tools;
        this.sky = sky;
        this.at = this.from = at;
        body = new NpcEntity(MceServices.get().npcs().types().npc(), Minecraft.getInstance().level);
        body.setNpcId(ResourceLocation.fromNamespaceAndPath("mce", "moth"));
        tools.anims()
                .bindMoves(
                        body, x -> List.of(new OwnMove(way < 1 ? "walk" : "idle", HeroFigure.ticks(), true, false, 1)));
    }

    Vec3 at() {
        return at;
    }

    /** It leaves for another place and is there after {@code seconds}. */
    void leave(double seconds) {
        from = at;
        way = 0;
        lasts = seconds;
    }

    boolean there() {
        return way >= 1;
    }

    /** How much of the way is behind it, slow at both ends. */
    double part() {
        return way * way * (3 - 2 * way);
    }

    /**
     * @param goal where it is going or stays; it may move
     * @param aside the way bends there in its middle
     * @param facing where it looks when it is there, in degrees
     */
    void step(float dt, Vec3 goal, Vec3 aside, float facing, float dust) {
        way = Math.min(1, way + dt / lasts);
        double k = part(), bend = Math.sin(k * Math.PI);
        Vec3 was = at;
        at = from.lerp(goal, k).add(aside.scale(bend));
        went = went.lerp(at.subtract(was).scale(1 / Math.max(dt, 0.001f)), Math.min(1, dt * 12));
        sky.dust(at, went, (way < 1 ? 70 : dust) * power, dt);
        float to = way < 1 && went.horizontalDistance() > 0.4
                ? (float) Math.toDegrees(Math.atan2(-went.x, went.z))
                : facing;
        to = Mth.rotLerp(Math.min(1, dt * 7), body.getYRot(), to);
        body.setPos(at.subtract(0, body.getBbHeight() / 2, 0));
        body.setYRot(to);
        body.setOldPosAndRot();
        body.yBodyRot = body.yBodyRotO = body.yHeadRot = body.yHeadRotO = to;
        body.tickCount = (int) HeroFigure.ticks();
    }

    void draw(Vec3 eye, PoseStack pose, MultiBufferSource to) {
        if (power <= 0.02f) return;
        var middle = at.subtract(eye).toVector3f();
        var up = new Vec3(0, 1, 0).toVector3f();
        tools.lights().add(body.getId(), middle, up, LIGHT.with(LIGHT.power() * power, LIGHT.color()));
        tools.lights().add("moth", middle, up, GLOW.with(GLOW.power() * power, GLOW.color()));
        float small = Math.min(1, power * 1.4f) * size;
        Vec3 here = at.subtract(eye);
        pose.pushPose();
        pose.translate(here.x, here.y, here.z);
        pose.mulPose(lean(here.scale(-1)));
        pose.scale(small, small, small);
        Minecraft.getInstance()
                .getEntityRenderDispatcher()
                .render(
                        body,
                        0,
                        -body.getBbHeight() / 2,
                        0,
                        body.getYRot(),
                        (float) (HeroFigure.ticks() % 1),
                        pose,
                        to,
                        LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** To the one who looks, a little, so that the wings are seen and not only their edge. */
    private static Quaternionf lean(Vec3 toEye) {
        Vec3 axis = new Vec3(0, 1, 0).cross(toEye.multiply(1, 0, 1).normalize());
        return new Quaternionf().rotateAxis(LEAN, axis.toVector3f());
    }

    void gone() {
        tools.anims().unbind(body);
    }
}
