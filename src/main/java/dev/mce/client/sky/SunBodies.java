package dev.mce.client.sky;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * The bodies near the player as boxes with moving legs and arms, so the sun throws a shadow of them (D212). A row of the
 * picture is one body: the ball around it, how wide and high it is, and then three points for each box.
 */
final class SunBodies {
    private static final int MOST = 24, BOXES = 6, WIDE = 2 + 3 * BOXES;
    private static final double FAR = 48;

    private static float strong;

    private final FloatBuffer data = MemoryUtil.memCallocFloat(MOST * WIDE * 4);
    private final int texture = GlStateManager._genTexture();
    private int count, row, boxes;
    private Vec3 eye;
    private Vector3f feet;
    private float yaw;

    SunBodies() {
        GlStateManager._bindTexture(texture);
        for (int what : new int[] {GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_TEXTURE_MAG_FILTER})
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, what, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
    }

    /** How strongly the sun throws shadows in this frame; 0 when it does not. */
    static void strong(float much) {
        strong = much;
    }

    /** Whether it has a shadow of its own form here, so the round spot under it is left out. */
    static boolean has(Entity e) {
        return strong > 0.2f
                && e.level().getBrightness(LightLayer.SKY, e.blockPosition().above()) > 11
                && e.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < FAR * FAR;
    }

    int texture() {
        return texture;
    }

    int count() {
        return count;
    }

    void look(ClientLevel level, Vec3 eye, float partial) {
        this.eye = eye;
        List<Entity> near = new ArrayList<>();
        for (Entity e : level.entitiesForRendering())
            if (!e.isInvisible() && !e.isSpectator() && e.getBbWidth() > 0.2f && e.position().distanceToSqr(eye) < FAR * FAR) near.add(e);
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
        count = Math.min(MOST, near.size());
        for (row = 0; row < count; row++) body(near.get(row), partial);
        if (count == 0) return;
        GlStateManager._bindTexture(texture);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glTexImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, WIDE, MOST, 0, GL11.GL_RGBA, GL11.GL_FLOAT, data);
    }

    private void put(int column, float a, float b, float c, float d) {
        int at = (row * WIDE + column) * 4;
        data.put(at, a).put(at + 1, b).put(at + 2, c).put(at + 3, d);
    }

    private void body(Entity e, float partial) {
        Vec3 at = e.getPosition(partial).subtract(eye);
        feet = new Vector3f((float) at.x, (float) at.y, (float) at.z);
        float w = e.getBbWidth(), h = e.getBbHeight();
        boxes = 0;
        yaw = e.getViewYRot(partial);
        if (!(e instanceof LivingEntity l)) box(0, h / 2, 0, w / 2, h / 2, w / 2, 0, 0, 0);
        else {
            yaw = Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot);
            float step = l.walkAnimation.position(partial) * 0.6662f, much = Math.min(1, l.walkAnimation.speed(partial));
            float swing = Mth.cos(step) * 1.1f * much, turn = Mth.wrapDegrees(Mth.rotLerp(partial, l.yHeadRotO, l.yHeadRot) - yaw);
            if (l.getPose() == Pose.SLEEPING || l.getPose() == Pose.SWIMMING || l.getPose() == Pose.FALL_FLYING || h < 0.6f)
                box(0, h / 2, 0, w / 2, h / 2, w / 2, 0, 0, 0);
            else if (h > 1.45f * w) stands(l, h, swing, turn);
            else walks(w, h, swing, turn);
        }
        put(0, feet.x, feet.y + h / 2, feet.z, Math.max(h, w * 1.6f) * 0.75f + 0.2f);
        put(1, w * 0.75f, h, boxes, 0);
    }

    /** On two legs: 32 dots high as the model of a player; a broad one is broad. */
    private void stands(LivingEntity l, float h, float swing, float turn) {
        float u = h / 1.8f * 0.9375f / 16, wide = Math.max(1, l.getBbWidth() / 0.6f * 1.8f / h), low = l.isCrouching() ? 0.5f : 0;
        box(0, 28 * u, 0, 4 * u, 4 * u, 4 * u, turn, 0, 0);
        box(0, 18 * u, 0, 4 * u * wide, 6 * u, 2 * u * wide, 0, low, 0);
        for (int side = -1; side <= 1; side += 2) {
            box(side * 6 * u * wide, 18 * u, 0, 2 * u, 6 * u, 2 * u, 0, swing * side, 6 * u);
            box(side * 2 * u * wide, 6 * u, 0, 1.9f * u * wide, 6 * u, 2 * u, 0, -swing * side, 6 * u);
        }
    }

    /** On four legs, with the head before it. */
    private void walks(float w, float h, float swing, float turn) {
        float half = w * 0.36f, belly = h * 0.42f, long_ = w * 0.62f;
        box(0, (belly + h * 0.9f) / 2, 0, half, (h * 0.9f - belly) / 2, long_, 0, 0, 0);
        box(0, h * 0.86f, long_ + w * 0.16f, w * 0.24f, h * 0.17f, w * 0.2f, turn * 0.4f, 0, 0);
        for (int i = 0; i < 4; i++) {
            int side = i % 2 * 2 - 1, end = i / 2 * 2 - 1;
            box(side * half * 0.62f, belly / 2, end * long_ * 0.76f, w * 0.12f, belly / 2, w * 0.12f, 0, swing * side * end, belly / 2);
        }
    }

    /** @param lean how far it swings forth, @param up how far over its middle it hangs */
    private void box(float x, float y, float z, float hx, float hy, float hz, float turn, float lean, float up) {
        Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(-yaw));
        Vector3f at = q.transform(new Vector3f(x, y + up, z)).add(feet);
        q.rotateY((float) Math.toRadians(-turn)).rotateX(lean);
        at.add(q.transform(new Vector3f(0, -up, 0)));
        int c = 2 + 3 * boxes++;
        put(c, at.x, at.y, at.z, 0);
        put(c + 1, hx, hy, hz, 0);
        put(c + 2, q.x, q.y, q.z, q.w);
    }
}
