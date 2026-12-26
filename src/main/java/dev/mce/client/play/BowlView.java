package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.MceServices;
import dev.mce.client.anim.OwnMove;
import dev.mce.data.model.Lamp;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.StillBowl;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The moth over a still bowl (D177), and how it looks in the water. It turns to whoever comes. */
final class BowlView implements BlockEntityRenderer<StillBowl.Still> {
    private static final Lamp LIGHT = Moth.lamp(0x9CC8FF, 0.85, 6, 0), GLOW = Moth.lamp(0x3F8CFF, 0.5, 2.6, 1.0);
    /** Where the water is, and how high over it the moth hangs. */
    private static final double WATER = 8.2 / 16, OVER = 0.98;

    private static final double SEEN = 40, FEELS = 5;
    private static final float SIZE = 0.52f, LEAN = 34 * Mth.DEG_TO_RAD;
    /** So far its side is turned to who has come: the wings are seen, not their edges. */
    private static final float ASIDE = 55;

    private final PlayTools tools;
    /** One body is drawn at every bowl. */
    private NpcEntity body;

    BowlView(PlayTools tools) {
        this.tools = tools;
    }

    private NpcEntity body() {
        var level = Minecraft.getInstance().level;
        if (body != null && body.level() == level) return body;
        if (body != null) tools.anims().unbind(body);
        body = new NpcEntity(MceServices.get().npcs().types().npc(), level);
        body.setNpcId(ResourceLocation.fromNamespaceAndPath("mce", "moth"));
        tools.anims().bindMoves(body, x -> List.of(new OwnMove("idle", HeroFigure.ticks(), true, false, 1)));
        return body;
    }

    @Override
    public void render(StillBowl.Still at, float partial, PoseStack pose, MultiBufferSource to, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos b = at.getBlockPos();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition(), bowl = Vec3.atLowerCornerOf(b).add(0.5, 0, 0.5);
        double far = bowl.distanceTo(eye);
        if (far > SEEN || mc.player == null) return;
        double t = HeroFigure.ticks() / 20 + (b.hashCode() & 63);
        Vec3 who = mc.player.getPosition(partial);
        float near = Mth.clamp((float) (FEELS - who.distanceTo(bowl)) / 3, 0, 1);
        near = near * near * (3 - 2 * near);
        double y = OVER + near * 0.16 + Math.sin(t * 1.1) * 0.035;
        float idle = (float) (t * 9 % 360), toward = (float) Math.toDegrees(Math.atan2(-(who.x - bowl.x), who.z - bowl.z)) + ASIDE;
        float yaw = Mth.rotLerp(near, idle, toward);
        Vector3f middle = bowl.add(0, y, 0).subtract(eye).toVector3f();
        Vector3f up = new Vector3f(0, 1, 0);
        tools.lights().add(b, middle, up, LIGHT.with(LIGHT.power() * (1 + 0.35 * near), LIGHT.color()));
        tools.lights().add(at, middle, up, GLOW);

        pose.pushPose();
        pose.translate(0.5, WATER - 0.03, 0.5);
        pose.scale(SIZE, 0.03f, SIZE);
        moth(yaw, pose, to);
        pose.popPose();
        pose.pushPose();
        pose.translate(0.5, y, 0.5);
        Vec3 back = eye.subtract(bowl).multiply(1, 0, 1).normalize(), axis = new Vec3(0, 1, 0).cross(back);
        if (axis.lengthSqr() > 0.01) pose.mulPose(new Quaternionf().rotateAxis(LEAN, axis.toVector3f()));
        pose.scale(SIZE, SIZE, SIZE);
        moth(yaw, pose, to);
        pose.popPose();
    }

    private void moth(float yaw, PoseStack pose, MultiBufferSource to) {
        NpcEntity m = body();
        m.setYRot(yaw);
        m.setOldPosAndRot();
        m.yBodyRot = m.yBodyRotO = m.yHeadRot = m.yHeadRotO = yaw;
        m.tickCount = (int) HeroFigure.ticks();
        Minecraft.getInstance()
                .getEntityRenderDispatcher()
                .render(m, 0, -m.getBbHeight() / 2, 0, yaw, (float) (HeroFigure.ticks() % 1), pose, to, LightTexture.FULL_BRIGHT);
    }
}
