package dev.mce.client.light;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * The bodies near the player as boxes, so the sun and the lamps throw a shadow of them (D212, D288). While a body is drawn
 * its parts are remembered as they are at this moment, so a waving arm has a waving shadow; one that is not drawn has the
 * form of a player who walks. A row of the picture is one body: the ball around it, how wide and high it is, and then
 * three points for each box.
 */
public final class BodyBoxes {
    private static final int MOST = 24, BOXES = 16, WIDE = 2 + 3 * BOXES;
    private static final double FAR = 48;

    /** So long a body that is not drawn any more keeps the form it had. */
    private static final long KEEPS = 1500;

    private static BodyBoxes only;
    private static float strong;
    /** While the world is drawn; and who is drawn just now. */
    private static boolean open;

    private static Entity who;
    private static Vec3 whoAt;
    private static final List<Part> parts = new ArrayList<>();
    private static final Map<Entity, Form> seen = new WeakHashMap<>();

    /** One box of a body, from where the body is. */
    private record Part(Vector3f at, Vector3f half, Quaternionf turn) {
        float much() {
            return half.x * half.y * half.z;
        }
    }

    private record Form(List<Part> parts, Vec3 from, float yaw, long when, int frame) {}

    private static int frame;

    /** A body as the lamps see it. */
    record Ball(Vector3f at, float radius, float wide, float high) {}

    private final List<Ball> balls = new ArrayList<>();
    private int looked = -1;

    private final FloatBuffer data = MemoryUtil.memCallocFloat(MOST * WIDE * 4);
    private final int texture = GlStateManager._genTexture();
    private int count, row, boxes;
    private Vec3 eye;
    private Vector3f feet;
    private float yaw;

    public static BodyBoxes get() {
        if (only == null) only = new BodyBoxes();
        return only;
    }

    private BodyBoxes() {
        GlStateManager._bindTexture(texture);
        for (int what : new int[] {GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_TEXTURE_MAG_FILTER})
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, what, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
    }

    /** How strongly the sun throws shadows in this frame; 0 when it does not. */
    public static void strong(float much) {
        strong = much;
    }

    /** Whether it has a shadow of its own form here, so the round spot under it is left out. */
    public static boolean has(Entity e) {
        return strong > 0.2f
                && e.level().getBrightness(LightLayer.SKY, e.blockPosition().above()) > 11
                && e.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < FAR * FAR;
    }

    public int texture() {
        return texture;
    }

    public int count() {
        return count;
    }

    List<Ball> balls() {
        return balls;
    }

    // --- what is drawn now ---

    /** A new picture of the world begins, or it is done. */
    static void open(boolean now) {
        if (now) frame++;
        open = now;
    }

    /** Somebody is going to be drawn there, seen from the eye. */
    public static void begin(Entity e, double x, double y, double z) {
        if (!open || e.isInvisible()) return;
        who = e;
        whoAt = new Vec3(x, y, z);
        parts.clear();
    }

    public static void end() {
        if (who == null) return;
        if (!parts.isEmpty()) {
            List<Part> all = new ArrayList<>(parts);
            if (all.size() > BOXES) all.sort(Comparator.comparingDouble(p -> -p.much()));
            seen.put(who, new Form(List.copyOf(all.subList(0, Math.min(BOXES, all.size()))), whoAt, yaw(who), Util.getMillis(), frame));
        }
        who = null;
    }

    public static boolean looks() {
        return who != null;
    }

    /** A box of the one who is drawn, in the space of {@code m}; clothes over a part are the same box again and do not count. */
    public static void part(Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1) {
        if (who == null || parts.size() > 60) return;
        Vector3f at = m.transformPosition(new Vector3f((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)).sub((float) whoAt.x, (float) whoAt.y, (float) whoAt.z);
        Vector3f size = m.getScale(new Vector3f());
        Vector3f half = new Vector3f((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2).mul(size);
        if (at.length() > 24 || half.x * half.y + half.y * half.z + half.x * half.z < 0.002f) return;
        for (Part p : parts) if (p.at.distanceSquared(at) < 0.004f && p.half.distanceSquared(half) < 0.02f) return;
        parts.add(new Part(at, half, m.getNormalizedRotation(new Quaternionf())));
    }

    private static float yaw(Entity e) {
        return e instanceof LivingEntity l ? l.yBodyRot : e.getYRot();
    }

    // --- the picture ---

    public void look(ClientLevel level, Vec3 eye, float partial) {
        if (looked == frame) return;
        looked = frame;
        balls.clear();
        this.eye = eye;
        List<Entity> near = new ArrayList<>();
        for (Entity e : level.entitiesForRendering())
            if (!e.isInvisible() && !e.isSpectator() && !(e instanceof HangingEntity) && e.getBbWidth() > 0.2f && e.position().distanceToSqr(eye) < FAR * FAR) near.add(e);
        // somebody who is only drawn and is not in the world, like the figures that turn
        seen.forEach((e, f) -> {
            if (f.frame == frame && e.level() == level && level.getEntity(e.getId()) != e) near.add(e);
        });
        near.sort(Comparator.comparingDouble(e -> from(e, eye).lengthSqr()));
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
        Form form = seen.get(e);
        boolean drawn = form != null && form.frame == frame;
        Vec3 at = drawn ? form.from : e.getPosition(partial).subtract(eye);
        feet = new Vector3f((float) at.x, (float) at.y, (float) at.z);
        float w = e.getBbWidth(), h = e.getBbHeight();
        boxes = 0;
        yaw = e.getViewYRot(partial);
        if (form != null && (drawn || Util.getMillis() - form.when < KEEPS)) remembered(form, yaw(e) - form.yaw);
        else if (!(e instanceof LivingEntity l)) box(0, h / 2, 0, w / 2, h / 2, w / 2, 0, 0, 0);
        else {
            yaw = Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot);
            float step = l.walkAnimation.position(partial) * 0.6662f, much = Math.min(1, l.walkAnimation.speed(partial));
            float swing = Mth.cos(step) * 1.1f * much, turn = Mth.wrapDegrees(Mth.rotLerp(partial, l.yHeadRotO, l.yHeadRot) - yaw);
            if (l.getPose() == Pose.SLEEPING || l.getPose() == Pose.SWIMMING || l.getPose() == Pose.FALL_FLYING || h < 0.6f)
                box(0, h / 2, 0, w / 2, h / 2, w / 2, 0, 0, 0);
            else if (h > 1.45f * w) stands(l, h, swing, turn);
            else walks(w, h, swing, turn);
        }
        float around = Math.max(h, w * 1.6f) * 0.75f + 0.2f;
        put(0, feet.x, feet.y + h / 2, feet.z, around);
        put(1, w * 0.75f, h, boxes, drawn ? 1 : 0); // 1: the boxes are just where it is seen, so a part throws a shadow on another
        balls.add(new Ball(new Vector3f(feet).add(0, h / 2, 0), around, w, h));
    }

    private static Vec3 from(Entity e, Vec3 eye) {
        Form f = seen.get(e);
        return f != null && f.frame == frame ? f.from : e.position().subtract(eye);
    }

    private void remembered(Form form, float turned) {
        Quaternionf more = new Quaternionf().rotateY((float) Math.toRadians(-turned));
        for (Part p : form.parts) {
            Vector3f at = more.transform(new Vector3f(p.at)).add(feet);
            Quaternionf q = new Quaternionf(more).mul(p.turn);
            int c = 2 + 3 * boxes++;
            put(c, at.x, at.y, at.z, 0);
            put(c + 1, Math.max(0.004f, p.half.x - 0.01f), Math.max(0.004f, p.half.y - 0.01f), Math.max(0.004f, p.half.z - 0.01f), 0);
            put(c + 2, q.x, q.y, q.z, q.w);
        }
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
