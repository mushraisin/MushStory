package dev.mce.editor;

import dev.mce.client.sky.SkyPainter;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.timeline.Heavens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Lands in the sky are taken hold of right in the picture (D186): pulled to their place, the wheel brings them nearer. */
final class BallHand {
    private static final int POINTS = 72;

    private final TimelineScreen s;
    private final Projection screen;
    private final PlanetCard card;
    private String held = "";
    private boolean moved;
    /** From the middle of the land to the hand, in degrees. */
    private double offTurn, offUp;

    BallHand(TimelineScreen s, Projection screen, PlanetCard card) {
        this.s = s;
        this.screen = screen;
        this.card = card;
    }

    boolean busy() {
        return !held.isEmpty();
    }

    private Vec3 ray(double x, double y) {
        return screen.ray(x / s.width, y / s.height);
    }

    private float yaw() {
        return s.place.frame().yaw();
    }

    /** The land under the mouse that nothing stands before, or null. */
    private String at(double x, double y) {
        if (s.line() == null || x < 0) return null;
        Vec3 ray = ray(x, y);
        for (String id : HeavenKeys.planets(s.tree.doc).reversed()) {
            Heavens.Ball b = card.ball(id);
            if (b == null) continue;
            Vector3f to = SkyPainter.way(b.turn(), b.up(), yaw());
            double off = Math.acos(Mth.clamp(ray.x * to.x + ray.y * to.y + ray.z * to.z, -1, 1));
            if (off < b.wide() && free(ray)) return id;
        }
        return null;
    }

    private boolean free(Vec3 ray) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        Vec3 eye = screen.eye(), end = eye.add(ray.scale(160));
        // a camera inside of a block looks out of it
        if (!mc.level.getBlockState(BlockPos.containing(eye)).isAir()) eye = eye.add(ray.scale(1.8));
        return mc.level.clip(new ClipContext(eye, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType()
                == HitResult.Type.MISS;
    }

    private double turn(Vec3 ray) {
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-ray.x, ray.z)) - yaw());
    }

    private static double up(Vec3 ray) {
        return Math.toDegrees(Math.asin(Mth.clamp(ray.y, -1, 1)));
    }

    boolean grab(double x, double y) {
        String id = at(x, y);
        if (id == null) return false;
        if (!s.view.picked.equals(id)) s.row(id);
        Heavens.Ball b = card.ball(id);
        Vec3 ray = ray(x, y);
        offTurn = Mth.wrapDegrees(b.turn() - turn(ray));
        offUp = b.up() - up(ray);
        held = id;
        moved = false;
        return true;
    }

    void drag(double x, double y) {
        Heavens.Ball b = card.ball(held);
        if (b == null) return;
        Vec3 ray = ray(x, y);
        double turn = Mth.wrapDegrees(turn(ray) + offTurn), up = Mth.clamp(up(ray) + offUp, -60, 90);
        if (!moved && Math.hypot(Mth.wrapDegrees(turn - b.turn()), up - b.up()) < 0.4) return;
        if (!moved) s.history.remember(s.tree);
        moved = true;
        // the way from one key to the next is the short one
        double near = b.turn() + Mth.wrapDegrees(turn - b.turn());
        card.change(held, k -> {
            KeyCard.put(k, "turn", Math.round(near * 2) / 2.0, 0);
            KeyCard.put(k, "up", Math.round(up * 2) / 2.0, 30);
        });
    }

    void release() {
        if (moved) {
            int n = SceneKeys.keys(s.tree.doc, HeavenKeys.planet(s.tree.doc, held)).size();
            s.edited();
            if (n > 1) s.told.say(card.t("moved.told", Card.number(s.time / 20.0)));
        }
        held = "";
        moved = false;
    }

    /** Nearer and farther. */
    boolean scroll(double x, double y, double by) {
        String id = at(x, y);
        if (id == null || !id.equals(s.view.picked)) return false;
        Heavens.Ball b = card.ball(id);
        s.history.remember(s.tree);
        double near = Mth.clamp(Heavens.near(b.gap(), b.size()) + by * 0.02, 0, 1);
        card.change(id, k -> KeyCard.put(k, "near", Math.round(near * 100) / 100.0, 0.3));
        return true;
    }

    /** A line around the picked one and the one under the mouse. */
    void render(GuiGraphics g, double x, double y) {
        String hot = busy() ? held : at(x, y);
        for (String id : HeavenKeys.planets(s.tree.doc)) {
            boolean mine = id.equals(s.view.picked);
            Heavens.Ball b = mine || id.equals(hot) ? card.ball(id) : null;
            if (b == null) continue;
            Vector3f to = SkyPainter.way(b.turn(), b.up(), yaw());
            Vector3f right = new Vector3f(to).cross(0, 1, 0);
            if (right.lengthSquared() < 1e-4f) right.set(1, 0, 0);
            right.normalize();
            Vector3f top = new Vector3f(right).cross(to);
            float r = (float) Math.tan(Math.min(1.4, b.wide() * 1.015));
            for (int i = 0; i < POINTS; i++) {
                double a = 2 * Math.PI * i / POINTS;
                Vector3f d = new Vector3f(to)
                        .fma((float) (r * Math.cos(a)), right)
                        .fma((float) (r * Math.sin(a)), top)
                        .mul(100);
                var at = screen.of(s.width, s.height, screen.eye().add(d.x, d.y, d.z));
                if (at.behind()) continue;
                int px = Math.round(at.x() + s.width / 2f), py = Math.round(at.y() + s.height / 2f);
                g.fill(px, py, px + 1, py + 1, mine ? Ui.gold() : 0xC0FFFFFF);
            }
        }
    }
}
