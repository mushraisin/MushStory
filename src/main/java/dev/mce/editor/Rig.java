package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.AnimVariants;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Pull;
import dev.mce.runtime.anim.Skeleton;
import dev.mce.runtime.anim.Skeleton.Joint;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Posing a body by its bones (D45), like in Blockbench and Blender: click a part, turn it by the rings,
 * move it by the arrows, or take a hand or a foot and the limb follows. R and G take the picked part
 * without a click, X, Y and Z keep to one axis.
 */
final class Rig {
    /** The body that is posed and where changes go. */
    interface Host {
        BodyPose pose();

        /** Pitch and yaw of the head against the body, radians. */
        Vector3f look();

        /** Before a change that is one step to undo. */
        void begin();

        /** Takes the change since {@link #begin} back. */
        void cancel();

        /** The document was changed by something else than {@link #set}. */
        void undone();

        /** What hands and feet are tied to. */
        Ties ties();

        /** {@code field}: one of {@link Part#FIELDS}. */
        void set(String field, String id, V3 to);
    }

    private static final int[][] EDGES = {
        {0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };
    private static final float SNAP = 15, FINE = 0.15f;

    private final Host host;
    private final FaceHandles face;
    Part part = Part.of(Bone.RIGHT_ARM);
    boolean turning = true, own = true, mirror, bones;
    /** Where the end of the picked part goes during the animation, or empty. */
    List<Vector3f> path = List.of();

    /** keys: taken by R or G, the mouse is not pressed; twists: a limb around itself, the elbow goes along. */
    private boolean held, begun, keys, twists;

    private int axis = Gizmo.NONE;
    private Gizmo grip;
    private Joint start;
    private Pull pull;
    private float angle;
    private final Vector3f way = new Vector3f();
    private double lastX, lastY;

    Rig(Host host) {
        this.host = host;
        face = new FaceHandles(host, this::write);
    }

    // --- the picked part ---

    private Gizmo gizmo(Sight s) {
        if (part.onFace()) return null;
        boolean turn = held ? grip.turns() : turning || !part.moves();
        if (part.end() != null) {
            Vector3f at = new Pull(host.pose(), part.end(), host.look()).end();
            return new Gizmo(s, at, whole(), false);
        }
        Joint j = Skeleton.of(host.pose(), part.bone(), host.look());
        Vector3f[] axes = whole();
        if (own) for (Vector3f a : axes) (turn ? j.turn() : j.carrier()).transform(a);
        return new Gizmo(s, j.at(), axes, turn);
    }

    /** To the right, up and forward of the whole figure. */
    private static Vector3f[] whole() {
        return new Vector3f[] {new Vector3f(-1, 0, 0), new Vector3f(0, -1, 0), new Vector3f(0, 0, -1)};
    }

    /** What is under the mouse: the end of a limb first, then the nearest bone; null for nothing. */
    private Part at(Sight s, double mx, double my) {
        for (Pull.Grip g : Pull.Grip.values()) {
            if (g.lower == null && g != Pull.Grip.ROOT) continue;
            float[] p = s.spot(end(g));
            if (p != null && Math.hypot(mx - p[0], my - p[1]) < 6) return part(g);
        }
        Part best = face.at(s, part, mx, my);
        if (best != null) return best;
        float near = Float.POSITIVE_INFINITY;
        Vector3f from = s.from(mx, my), into = s.way(mx, my);
        for (Bone b : Bone.values()) {
            float far = Skeleton.hit(Skeleton.of(host.pose(), b, host.look()), from, into);
            if (far >= near) continue;
            near = far;
            best = Part.of(b);
        }
        return best;
    }

    private static Part part(Pull.Grip g) {
        return g == Pull.Grip.ROOT ? Part.of(Bone.ROOT) : Part.of(g);
    }

    private Vector3f end(Pull.Grip g) {
        return g == Pull.Grip.ROOT
                ? Skeleton.of(host.pose(), Bone.ROOT, host.look()).at()
                : new Pull(host.pose(), g, host.look()).end();
    }

    void cycle(int by) {
        part = Part.ALL.get(Math.floorMod(Part.ALL.indexOf(part) + by, Part.ALL.size()));
    }

    /** The way the end of the picked part goes from one time to another. */
    List<Vector3f> way(DoubleFunction<BodyPose> at, int from, int to) {
        List<Vector3f> out = new ArrayList<>();
        double step = Math.max(1, (to - from) / 80.0);
        for (double t = from; !part.onFace() && t <= to + 0.01; t += step) {
            BodyPose p = at.apply(t);
            out.add(
                    part.end() != null
                            ? new Pull(p, part.end(), host.look()).end()
                            : Skeleton.of(p, part.bone(), host.look()).tip());
        }
        return out;
    }

    // --- taking and pulling ---

    boolean busy() {
        return held || face.busy();
    }

    /** True when a handle or a part of the body is there; the empty picture is for the view. */
    boolean click(Sight s, double mx, double my, int button) {
        if (held) { // taken by a key: a click leaves it so, the right button takes it back
            if (button == 1) cancel();
            else held = false;
            return true;
        }
        if (button == 1) {
            Part p = at(s, mx, my);
            if (p == null || p.end() == null) return false;
            part = p;
            take(gizmo(s), Gizmo.FREE, mx, my, false);
            twists = true;
            return true;
        }
        if (button != 0) return false;
        Part own = face.click(s, part, mx, my);
        if (own != null) {
            part = own;
            return true;
        }
        Gizmo g = gizmo(s);
        int over = g == null ? Gizmo.NONE : g.over(mx, my);
        if (over != Gizmo.NONE) {
            take(g, over, mx, my, false);
            return true;
        }
        Part p = at(s, mx, my);
        if (p == null) return false;
        part = p;
        if (p.end() != null) take(gizmo(s), Gizmo.FREE, mx, my, false); // pulled right away
        return true;
    }

    private void take(Gizmo g, int axis, double mx, double my, boolean keys) {
        held = true;
        begun = false;
        this.keys = keys;
        twists = keys && turning && part.end() != null;
        this.axis = axis;
        grip = g;
        angle = 0;
        way.zero();
        lastX = mx;
        lastY = my;
        start = part.bone() == null ? null : Skeleton.of(host.pose(), part.bone(), host.look());
        pull = part.end() == null ? null : new Pull(host.pose(), part.end(), host.look());
    }

    /** R, G and the axes; true when the key was for the body. */
    boolean key(Sight s, int code, int mods, double mx, double my) {
        if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) return false;
        int a = code == GLFW.GLFW_KEY_X ? 0 : code == GLFW.GLFW_KEY_Y ? 1 : code == GLFW.GLFW_KEY_Z ? 2 : Gizmo.NONE;
        if (held) {
            if (code == GLFW.GLFW_KEY_ESCAPE) cancel();
            else if (code == GLFW.GLFW_KEY_ENTER) held = false;
            else if (!twists && a != Gizmo.NONE && grip.axes()[a] != null) {
                axis = axis == a ? Gizmo.FREE : a;
                angle = 0;
                way.zero();
            }
            return true;
        }
        if (face.busy()) {
            if (code == GLFW.GLFW_KEY_ESCAPE) face.cancel();
            return true;
        }
        boolean turn = code == GLFW.GLFW_KEY_R;
        if (!turn && code != GLFW.GLFW_KEY_G || part.onFace()) return false;
        boolean before = turning;
        turning = turn;
        if (!turn && !part.moves()) { // a joint cannot be moved
            turning = before;
            return true;
        }
        take(gizmo(s), Gizmo.FREE, mx, my, true);
        return true;
    }

    private void cancel() {
        held = false;
        if (begun) host.cancel();
    }

    void release() {
        if (!keys) held = false;
        face.release();
    }

    /** The mouse went on; true when something is held. */
    boolean move(double mx, double my) {
        if (face.busy()) face.move(mx, my);
        if (!held) return face.busy();
        if (mx == lastX && my == lastY) return true;
        float fine = Mods.shift() ? FINE : 1;
        if (twists) angle += (float) (mx - lastX) * 0.8f * fine;
        else if (grip.turns()) angle += grip.turned(axis, lastX, lastY, mx, my) * fine;
        else way.add(grip.moved(axis, lastX, lastY, mx, my).mul(fine));
        lastX = mx;
        lastY = my;
        if (!begun) host.begin();
        begun = true;
        if (twists) {
            pull.twist(step(angle, SNAP)).rot().forEach((b, v) -> write("rot", b, v));
            return true;
        }
        if (grip.turns()) {
            Vector3f a = axis == Gizmo.FREE ? grip.sight().way(grip.at()) : grip.axes()[axis];
            write("rot", start.bone(), Skeleton.turned(start, a, step(angle, SNAP), host.look()));
            return true;
        }
        Vector3f by = new Vector3f(step(way.x, 1), step(way.y, 1), step(way.z, 1));
        if (pull == null) {
            write("pos", start.bone(), Skeleton.moved(start, by));
        } else {
            Vector3f to = pull.end().add(by);
            if (host.ties().pull(part, to)) return true;
            Pull.Change c = pull.to(to);
            c.rot().forEach((b, v) -> write("rot", b, v));
            c.pos().forEach((b, v) -> write("pos", b, v));
        }
        return true;
    }

    private static float step(float v, float step) {
        return Mods.ctrl() ? Math.round(v / step) * step : v;
    }

    /** Writes a bone, and the one on the other side when both are posed together. */
    void write(String field, Bone b, V3 v) {
        host.set(field, b.id, v);
        Bone other = AnimVariants.other(b);
        if (!mirror || other == b) return;
        host.set(field, other.id, field.equals("rot") ? new V3(v.x(), -v.y(), -v.z()) : new V3(-v.x(), v.y(), v.z()));
    }

    /** The same for an eye, a brow or the mouth. */
    void write(String field, Part p, V3 v) {
        host.set(field, p.id(), v);
        Part other = Part.of(AnimVariants.other(p.feature()));
        if (!mirror || other == p) return;
        host.set(field, other.id(), field.equals("facePos") ? new V3(-v.x(), v.y(), -v.z()) : v);
    }

    // --- drawing ---

    /** {@code over}: the mouse is in the picture. */
    void render(GuiGraphics g, Font font, Sight s, double mx, double my, boolean over) {
        Gizmo gizmo = gizmo(s);
        int hot = held ? axis : over && gizmo != null ? gizmo.over(mx, my) : Gizmo.NONE;
        Part under = held || !over || hot != Gizmo.NONE ? null : at(s, mx, my);
        if (face.busy()) under = null;
        if (under != null && under != part && !under.onFace()) outline(g, s, under, Ui.fade(Ui.text(), 0.7f));
        if (!part.onFace()) outline(g, s, part, Ui.gold());
        else face.render(g, s, part, under, mx, my);
        if (under != null && under.onFace() && !part.onFace()) face.outline(g, s, under);
        if (bones) for (Bone b : Bone.values()) bone(g, s, b);
        path(g, s);
        for (Pull.Grip e : Pull.Grip.values()) {
            if (e.lower == null && e != Pull.Grip.ROOT) continue;
            Part p = part(e);
            float[] at = s.spot(end(e));
            if (at == null || p == part) continue;
            float r = p == under ? 4.5f : 3.5f;
            Ui.disc(g, at[0], at[1], r, Ui.deep(0xC0));
            if (p.end() != null && !host.ties().now(p).isEmpty()) {
                Ui.disc(g, at[0], at[1], 6.5f, Ui.deep(0xC0));
                Icon.BIND.draw(g, at[0], at[1], 9, 0, p == under ? Ui.gold() : Ui.blue(), false);
                continue;
            }
            Ui.ring(g, at[0], at[1], r, 1.1f, 0, 360, p == under ? Ui.gold() : Ui.text());
        }
        if (gizmo != null) gizmo.render(g, hot, held);
        if (face.busy()) tip(g, font, face.amount(), mx, my);
        else if (held && begun) tip(g, font, amount(), mx, my);
        else if (under != null) tip(g, font, under.name().getString(), mx, my);
    }

    private String amount() {
        String name = axis == Gizmo.FREE ? "" : "XYZ".charAt(axis) + "  ";
        if (twists || grip.turns()) return name + Math.round(step(angle, SNAP)) + "°";
        float far = axis == Gizmo.FREE ? way.length() : way.dot(grip.axes()[axis]);
        return name + Math.round(step(far, 1) * 10) / 10.0;
    }

    static void tip(GuiGraphics g, Font font, String text, double mx, double my) {
        int w = font.width(text) + 10;
        int x = (int) Math.min(g.guiWidth() - w - 2, mx + 12), y = (int) Math.max(2, my - 18);
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        Ui.panel(g, x, y, x + w, y + 15);
        g.drawString(font, text, x + 5, y + 4, Ui.gold());
        g.pose().popPose();
    }

    private void outline(GuiGraphics g, Sight s, Part p, int color) {
        Bone b = p.bone() != null ? p.bone() : p.end() != null ? p.end().lower : Bone.HEAD;
        Joint j = Skeleton.of(host.pose(), b, host.look());
        List<Vector3f> corners = Skeleton.corners(j);
        if (corners.isEmpty()) return;
        Vector3f middle = new Vector3f();
        corners.forEach(c -> middle.add(new Vector3f(c).div(8)));
        Vector3f into = s.way(middle);
        for (int[] e : EDGES) {
            Vector3f a = corners.get(e[0]), c = corners.get(e[1]);
            // an edge is hidden when both sides that meet in it look away
            Vector3f out = new Vector3f(a).add(c).mul(0.5f).sub(middle);
            boolean back = out.dot(into) > 0.6f * out.length();
            float[] p0 = s.spot(a), p1 = s.spot(c);
            if (p0 != null && p1 != null)
                Strokes.line(g, p0[0], p0[1], p1[0], p1[1], 1, back ? Ui.fade(color, 0.25f) : color);
        }
        g.flush();
    }

    /** A long diamond from the start of a bone to its end. */
    private void bone(GuiGraphics g, Sight s, Bone b) {
        if (b == Bone.ROOT) return;
        Joint j = Skeleton.of(host.pose(), b, host.look());
        float[] a = s.spot(j.at()), z = s.spot(j.tip());
        if (a == null || z == null) return;
        float dx = z[0] - a[0], dy = z[1] - a[1], half = 0.13f;
        float x = a[0] + dx * 0.2f, y = a[1] + dy * 0.2f;
        int line = part.bone() == b ? Ui.gold() : 0xFFBFD0FF, fill = Ui.fade(line, 0.4f);
        float[] q = {a[0], a[1], x - dy * half, y + dx * half, z[0], z[1], x + dy * half, y - dx * half};
        Strokes.quad(g, q, fill, fill, fill, fill);
        for (int i = 0; i < 4; i++) {
            int k = (i + 1) % 4;
            Strokes.line(g, q[2 * i], q[2 * i + 1], q[2 * k], q[2 * k + 1], 0.8f, line);
        }
        Ui.disc(g, a[0], a[1], 1.8f, line);
    }

    private void path(GuiGraphics g, Sight s) {
        float[] last = null;
        for (int i = 0; i < path.size(); i++) {
            float[] p = s.spot(path.get(i));
            if (p != null && last != null) Strokes.line(g, last[0], last[1], p[0], p[1], 1, 0x90FFD479);
            last = p;
        }
        g.flush();
    }
}
