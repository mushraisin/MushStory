package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * What keeps a world shut (D233): a heavy chain goes round the edge of its land from one iron bracket to the next, and
 * its two ends meet in front in a large lock. When it opens the bow springs up, the lock falls, and the chain runs off
 * after it from both sides. Counted in blocks of the island; made once.
 */
final class RealmLock {
    private static final int LIGHT = LightTexture.pack(IsleLook.DIM + 1, 0), BRACKETS = 9;
    /** Half the way between the two brackets the lock hangs between. */
    private static final double GAP = 0.36;

    private static final double LINK = 0.62, SAG = 0.75, FALL = 26;
    private static final float SIDE = 0.86f, WIDE = 3, HIGH = 2.5f, DEEP = 1.13f, SIZE = 0.8f;

    /** How much of the picture of bars the bow takes. */
    private static final float BOW_U = 6 / 16f;

    /** @param far how far from the lock it is along the edge, 0 to 1 */
    private record Placed(Matrix4f at, double far) {}

    private final Smith link = new Smith(), bracket = new Smith(), body = new Smith(), moth = new Smith(), bow = new Smith();
    private final List<Placed> links = new ArrayList<>(), brackets = new ArrayList<>();
    private final double front;
    /** Where the bow hangs in the chain. */
    final Vec3 hangs;

    private final double[] edge = new double[72], land = new double[72];

    /** @param front the side the lock is on, 0 is +z */
    RealmLock(IsleLook isle, double front) {
        this.front = front;
        measure(isle);
        smith();
        List<Vec3> pins = new ArrayList<>();
        double[] turns = new double[BRACKETS + 1];
        for (int i = 0; i <= BRACKETS; i++) {
            double a = turns[i] = front + GAP + (2 * Math.PI - 2 * GAP) * i / BRACKETS;
            double r = reach(a, 0.05), y = ground(a);
            brackets.add(new Placed(new Matrix4f().translation(dir(a, r, y).toVector3f()).rotateY((float) a), far(a)));
            pins.add(dir(a, r + 0.42, y));
        }
        for (int i = 0; i < BRACKETS; i++) lay(pins.get(i), pins.get(i + 1), turns[i], turns[i + 1], i);
        double low = (pins.get(0).y + pins.get(BRACKETS).y) / 2 - 0.45;
        hangs = dir(front, reach(front, GAP) + 0.75, low);
        lay(pins.get(0), hangs, turns[0], front, 0);
        lay(pins.get(BRACKETS), hangs, turns[BRACKETS], front + 2 * Math.PI, 0);
    }

    // --- the edge of the land ---

    private void measure(IsleLook isle) {
        for (int i = 0; i < edge.length; i++) {
            double a = 2 * Math.PI * i / edge.length;
            for (double r = 9; r > 0.5; r -= 0.2) {
                int y = isle.ground((int) Math.round(Math.sin(a) * r), (int) Math.round(Math.cos(a) * r));
                if (y == Integer.MIN_VALUE) continue;
                edge[i] = r;
                land[i] = y;
                break;
            }
        }
        double[] sorted = land.clone();
        java.util.Arrays.sort(sorted);
        double usual = sorted[sorted.length / 2]; // one high place does not pull the chain up
        for (int i = 0; i < land.length; i++) land[i] = Mth.clamp(land[i], usual - 1, usual + 1);
    }

    private static int cell(double a, int of) {
        return Math.floorMod((int) Math.round(a / (2 * Math.PI) * of), of);
    }

    /** How far the land goes there or a little beside it. */
    private double reach(double a, double beside) {
        double far = 0;
        for (double b = -beside; b <= beside + 1e-6; b += 0.05) far = Math.max(far, edge[cell(a + b, edge.length)]);
        return Math.max(1.5, far);
    }

    private double ground(double a) {
        return land[cell(a, land.length)] - 0.7;
    }

    private double far(double a) {
        return Math.abs(Mth.wrapDegrees(Math.toDegrees(a - front))) / 180;
    }

    private static Vec3 dir(double a, double r, double y) {
        return new Vec3(Math.sin(a) * r, y, Math.cos(a) * r);
    }

    /** Links from one place to another; they hang through and go round what stands in the way. */
    private void lay(Vec3 from, Vec3 till, double a0, double a1, int odd) {
        List<Vec3> way = new ArrayList<>();
        double r0 = Math.hypot(from.x, from.z), r1 = Math.hypot(till.x, till.z), sag = SAG * Math.min(1, Math.abs(a1 - a0));
        for (int i = 0; i <= 48; i++) {
            double t = i / 48.0, a = Mth.lerp(t, a0, a1), r = Math.max(Mth.lerp(t, r0, r1), i % 48 == 0 ? 0 : reach(a, 0.08) + 0.3);
            way.add(dir(a, r, Mth.lerp(t, from.y, till.y) - sag * 4 * t * (1 - t)));
        }
        double all = 0;
        for (int i = 1; i < way.size(); i++) all += way.get(i).distanceTo(way.get(i - 1));
        int n = Math.max(2, (int) Math.round(all / LINK));
        double step = all / n, gone = 0;
        Vec3 last = way.get(0);
        int made = 0;
        for (int i = 1; i < way.size() && made < n; i++) {
            Vec3 p = way.get(i);
            gone += p.distanceTo(way.get(i - 1));
            if (gone < step - 1e-6 && i < way.size() - 1) continue;
            gone -= step;
            Vec3 along = p.subtract(last);
            Matrix4f at = new Matrix4f().translation(last.add(along.scale(0.5)).toVector3f());
            double a = Math.atan2(last.x, last.z);
            at.mul(Smith.along(along, (float) (a + (made + odd) % 2 * Math.PI / 2 + Math.PI / 4)));
            links.add(new Placed(at.scale(1, (float) Math.max(0.6, along.length() / LINK), 1), far(a)));
            last = p;
            made++;
        }
    }

    /** How far the lock reaches below the feet. */
    double low() {
        return hangs.y - (BOW + HIGH) * SIZE;
    }

    // --- what it is made of ---

    private void smith() {
        var iron = Smith.sprite("realm_iron");
        var bar = Smith.sprite("realm_bar");
        // a link is an oval of eight pieces
        double t = 0.17, l = LINK + 0.24, w = 0.52, c = 0.13;
        for (int s = -1; s <= 1; s += 2) {
            thin(link, bar, s * (w - t) / 2, 0, 0, t, l - 2 * c - t + 0.06);
            thin(link, bar, 0, s * (l - t) / 2, Math.PI / 2, t, w - 2 * c - t + 0.06);
            for (int k = -1; k <= 1; k += 2)
                thin(link, bar, s * ((w - t) / 2 - c / 2), k * ((l - t) / 2 - c / 2), s * k * Math.PI / 4, t, c * 1.42 + 0.07);
        }
        bracket.box(iron, 0, 0, -0.02, 0.99, 1.12, 0.3).plate(Smith.sprite("realm_plate"), 0, 0.14, 1, 1.125, 0.5f, 18 / 32f);
        bracket.bar(bar, new Matrix4f().translation(0, 0.18f, 0.3f).rotateX((float) Math.PI / 2), 0.24, 0.4, 0, BOW_U);
        bracket.bar(bar, new Matrix4f().translation(0, 0.05f, 0.5f), 0.24, 0.5, 0, BOW_U);

        // the body: leaves of iron in a frame of brass, and a moth laid on it that is thick
        body.box(iron, 0, 0, 0, WIDE - 0.06, HIGH - 0.06, DEEP - 0.02);
        for (int s = 0; s < 2; s++) {
            float turn = (float) (s * Math.PI);
            body.plate(Smith.sprite("realm_lock"), turn, DEEP / 2 + 0.06, WIDE, HIGH, 48 / 64f, 40 / 64f);
            body.plate(Smith.sprite("realm_side"), turn + (float) Math.PI / 2, WIDE / 2 + 0.01, DEEP + 0.12, HIGH, 20 / 32f, 40 / 64f);
            for (int k = 0; k < 4; k++)
                moth.plate(Smith.sprite("realm_moth"), turn, DEEP / 2 + 0.08 + k * 0.035, WIDE, HIGH, 48 / 64f, 40 / 64f);
        }
        for (int s = -1; s <= 1; s += 2) {
            body.plate(Smith.sprite("realm_top"), new Matrix4f().rotateX((float) (-s * Math.PI / 2)), HIGH / 2, WIDE, DEEP + 0.12, 48 / 64f, 20 / 32f);
            body.box(iron, s * SIDE, HIGH / 2 + 0.08, 0, 0.6, 0.18, 0.6);
        }
        // the bow bends in six steps
        double y = HIGH / 2 + 0.2, leg = 0.62, thick = 0.38;
        for (int s = -1; s <= 1; s += 2) thin(bow, bar, s * SIDE, y + leg / 2, 0, thick, leg, 0, BOW_U);
        int n = 6;
        double r = SIDE, step = Math.PI / n;
        for (int i = 0; i < n; i++) {
            double a = (i + 0.5) * step;
            thin(bow, bar, Math.cos(a) * r, y + leg + Math.sin(a) * r * 0.86, a, thick, r * step + 0.14, 0, BOW_U);
        }
    }

    private static void thin(Smith to, TextureAtlasSprite of, double x, double y, double turn, double thick, double length) {
        thin(to, of, x, y, turn, thick, length, 0.5f, 11 / 16f);
    }

    private static void thin(Smith to, TextureAtlasSprite of, double x, double y, double turn, double thick, double length, float u0, float u1) {
        to.bar(of, new Matrix4f().translation((float) x, (float) y, 0).rotateZ((float) turn), thick, length, u0, u1);
    }

    /** How high the inside of the bow is above the middle of the lock. */
    private static final float BOW = HIGH / 2 + 0.2f + 0.62f + 0.86f * SIDE - 0.19f;

    /** @param open 0 while it is shut, 1 when all has fallen */
    void draw(PoseStack pose, MultiBufferSource to, float open, double clock) {
        VertexConsumer v = to.getBuffer(Sheets.solidBlockSheet());
        double time = Math.max(0, open - 0.22) / 0.78;
        for (Placed p : links) one(pose, v, link, p, time, 0.42);
        for (Placed p : brackets) one(pose, v, bracket, p, Math.max(0, time - 0.2), 0.42);
        pose.pushPose();
        if (hang(pose, open, clock)) {
            body.draw(pose.last(), v, LIGHT);
            float up = Mth.clamp(open / 0.14f, 0, 1); // the bow springs up and to the side
            pose.translate(0, 0.5 * up * (2 - up), 0);
            pose.translate(SIDE, 0, 0);
            pose.mulPose(com.mojang.math.Axis.YP.rotation(-0.9f * up));
            pose.translate(-SIDE, 0, 0);
            bow.draw(pose.last(), v, LIGHT);
        }
        pose.popPose();
        pose.pushPose();
        if (hang(pose, open, clock)) moth.draw(pose.last(), to.getBuffer(Sheets.cutoutBlockSheet()), LIGHT);
        pose.popPose();
    }

    private static void one(PoseStack pose, VertexConsumer v, Smith what, Placed p, double time, double late) {
        double t = Math.max(0, time - p.far * late), down = FALL * t * t;
        if (down > 16) return;
        pose.pushPose();
        pose.translate(0, -down, 0);
        pose.mulPose(p.at);
        if (t > 0) pose.mulPose(new Matrix4f().rotateXYZ((float) (t * 5 * (p.far - 0.3)), (float) t * 3, 0));
        what.draw(pose.last(), v, LIGHT);
        pose.popPose();
    }

    /** Takes the pose to the middle of the lock; false when it is gone. It swings a little in the chain. */
    private boolean hang(PoseStack pose, float open, double clock) {
        double t = Math.max(0, open - 0.2) / 0.8, down = FALL * t * t;
        if (down > 16) return false;
        pose.translate(hangs.x, hangs.y - down, hangs.z);
        pose.mulPose(com.mojang.math.Axis.YP.rotation((float) (front + t * 0.7)));
        pose.mulPose(com.mojang.math.Axis.ZP.rotation((float) (0.035 * Math.sin(clock * 0.9) - t * 1.6)));
        pose.mulPose(com.mojang.math.Axis.XP.rotation((float) (0.02 * Math.sin(clock * 0.7 + 1) + t * 1.1)));
        pose.scale(SIZE, SIZE, SIZE);
        pose.translate(0, -BOW, 0);
        return true;
    }
}
