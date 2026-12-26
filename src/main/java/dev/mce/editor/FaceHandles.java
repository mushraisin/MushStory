package dev.mce.editor;

import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.data.model.FaceDef.Marks;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.FacePlace;
import dev.mce.runtime.anim.Skeleton;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * An eye, a brow or the mouth taken right on the face (D58): pulled inside its frame it moves, by a corner
 * it grows or shrinks, by the dot above it turns.
 */
final class FaceHandles {
    /** Where the writes go; {@code Rig} adds the other side. */
    interface Out {
        void write(String field, Part part, V3 v);
    }

    private enum Hold {
        MOVE,
        SIZE,
        TURN
    }

    /** From this many units of the screen for a pixel of the face its parts can be clicked. */
    static final float NEAR = 6;

    /** A face smaller than this is come up to in a scene. */
    static final float WORK = 14;

    private static final float STEM = 9;

    private final Rig.Host host;
    private final Out out;
    private Hold hold;
    private Part part;
    private Sight sight;
    private boolean begun;
    private V3 pos, size; // as they were when taken
    private float[] taken; // the mouse on the face then
    private FacePlace was;

    FaceHandles(Rig.Host host, Out out) {
        this.host = host;
        this.out = out;
    }

    // --- where things are ---

    private Skeleton.Joint head() {
        return Skeleton.of(host.pose(), Bone.HEAD, host.look());
    }

    /** A point of the face on the screen, or null when it is behind the eye. */
    private float[] spot(Sight s, Skeleton.Joint head, float[] p) {
        return s.spot(
                head.turn().transform(new Vector3f(p[0] - 4, p[1] - 8, -4.1f)).add(head.at()));
    }

    /** The point of the face under the mouse, or null when the face looks away. */
    private float[] face(Sight s, double mx, double my) {
        Skeleton.Joint head = head();
        Quaternionf back = new Quaternionf(head.turn()).conjugate();
        Vector3f from = back.transform(s.from(mx, my).sub(head.at())), way = back.transform(s.way(mx, my));
        if (way.z < 0.05f) return null;
        float far = (-4.1f - from.z) / way.z;
        return new float[] {from.x + way.x * far + 4, from.y + way.y * far + 8};
    }

    /** Where the skin has it. */
    static Optional<Box> box(Marks m, Feature f) {
        return switch (f) {
            case LOOK -> Optional.empty(); // the pupils go where the eyes look
            case RIGHT_EYE -> side(m.eyes(), true);
            case LEFT_EYE -> side(m.eyes(), false);
            case RIGHT_BROW -> side(m.brows(), true);
            case LEFT_BROW -> side(m.brows(), false);
            case MOUTH -> m.mouth().flatMap(l -> l.stream().findFirst());
        };
    }

    private static Optional<Box> side(Optional<java.util.List<Box>> all, boolean left) {
        return all.flatMap(l -> l.stream().filter(b -> b.onLeft() == left).findFirst());
    }

    private Optional<Box> box(Part p) {
        return p.feature() == null ? Optional.empty() : box(host.pose().places(), p.feature());
    }

    /** The place of a part now; never {@link FacePlace#SAME}, so that points can be taken back. */
    private FacePlace place(BodyPose pose, Feature f, Box b) {
        FacePlace p = FacePlace.of(pose, f, b);
        return !p.same() ? p : new FacePlace(b.x() + b.width() / 2, b.y() + b.height() / 2, 0, 0, 0, 1, 1);
    }

    // --- taking and pulling ---

    /** The part of the face under the mouse; from far away only when a part of the face is picked already. */
    Part at(Sight s, Part picked, double mx, double my) {
        float[] p = face(s, mx, my);
        if (p == null || p[0] < 0 || p[1] < 0 || p[0] > 8 || p[1] > 8) return null;
        if (!picked.onFace() && s.scale(head().at()) < NEAR) return null;
        Part best = null;
        for (Part one : Part.ALL) {
            Optional<Box> b = box(one);
            if (b.isEmpty()) continue;
            FacePlace place = place(host.pose(), one.feature(), b.get());
            float[] l = place.from(p[0], p[1]);
            boolean in = Math.abs(l[0]) <= Math.max(0.5f, b.get().width() * place.wide() / 2)
                    && Math.abs(l[1]) <= Math.max(0.5f, b.get().height() * place.tall() / 2);
            if (in && (best == null || one == picked)) best = one;
        }
        return best;
    }

    /** What of the frame is under the mouse, or null. */
    private Hold over(Sight s, Part p, double mx, double my) {
        float[][] c = frame(s, p);
        if (c == null) return null;
        if (Math.hypot(mx - c[4][0], my - c[4][1]) < 5) return Hold.TURN;
        for (int i = 0; i < 4; i++) if (Math.hypot(mx - c[i][0], my - c[i][1]) < 4) return Hold.SIZE;
        return at(s, p, mx, my) == p ? Hold.MOVE : null;
    }

    /** Four corners of the frame, the dot to turn it and the middle of its upper side. */
    private float[][] frame(Sight s, Part p) {
        Optional<Box> b = box(p);
        if (b.isEmpty()) return null;
        Skeleton.Joint head = head();
        if (head.turn().transform(new Vector3f(0, 0, 1)).dot(s.way(head.at())) < 0.05f) return null;
        FacePlace place = place(host.pose(), p.feature(), b.get());
        float x0 = b.get().x(),
                y0 = b.get().y(),
                x1 = b.get().right(),
                y1 = b.get().bottom();
        float[][] at = {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}}, out = new float[6][];
        for (int i = 0; i < 4; i++) if ((out[i] = spot(s, head, place.to(at[i][0], at[i][1]))) == null) return null;
        out[5] = new float[] {(out[0][0] + out[1][0]) / 2, (out[0][1] + out[1][1]) / 2};
        float dx = out[1][0] - out[0][0], dy = out[1][1] - out[0][1], far = Math.max(1, (float) Math.hypot(dx, dy));
        out[4] = new float[] {out[5][0] + dy / far * STEM, out[5][1] - dx / far * STEM};
        return out;
    }

    /** True when the click was for the frame of the picked part or for another part of the face. */
    Part click(Sight s, Part picked, double mx, double my) {
        Hold h = over(s, picked, mx, my);
        Part p = h != null ? picked : at(s, picked, mx, my);
        if (p == null) return null;
        float[] on = face(s, mx, my);
        if (on == null) return p;
        part = p;
        hold = h == null ? Hold.MOVE : h;
        sight = s;
        begun = false;
        taken = on;
        pos = p.now(host.pose(), "facePos");
        size = p.now(host.pose(), "faceSize");
        was = place(host.pose(), p.feature(), box(p).orElseThrow());
        return p;
    }

    boolean busy() {
        return hold != null;
    }

    void release() {
        hold = null;
    }

    void cancel() {
        hold = null;
        if (begun) host.cancel();
    }

    void move(double mx, double my) {
        float[] p = face(sight, mx, my);
        if (p == null || !begun && Math.hypot(p[0] - taken[0], p[1] - taken[1]) < 0.04) return;
        if (!begun) host.begin();
        begun = true;
        float fine = Mods.shift() ? 0.15f : 1;
        float[] a = was.from(taken[0], taken[1]), b = was.from(p[0], p[1]);
        switch (hold) {
            case MOVE ->
                out.write(
                        "facePos",
                        part,
                        new V3(
                                step(pos.x() - (p[0] - taken[0]) * fine, 0.5),
                                step(pos.y() - (p[1] - taken[1]) * fine, 0.5),
                                pos.z()));
            case SIZE -> {
                double w = grown(a[0], b[0]), h = grown(a[1], b[1]);
                if (Mods.ctrl()) w = h = Math.max(w, h); // keeps its shape
                out.write("faceSize", part, new V3(big(size.x() * w), big(size.y() * h), 1));
            }
            case TURN -> {
                double by = Math.toDegrees(Math.atan2(b[1], b[0]) - Math.atan2(a[1], a[0]));
                by = net.minecraft.util.Mth.wrapDegrees(by) * fine;
                out.write("facePos", part, new V3(pos.x(), pos.y(), step(pos.z() + by, 15)));
            }
        }
    }

    private static double grown(float from, float to) {
        return Math.abs(from) < 0.05f ? 1 : Math.max(0.02, to / from);
    }

    private static double big(double v) {
        return Math.clamp(v, 0.05, FacePlace.BIG);
    }

    private static double step(double v, double step) {
        return Mods.ctrl() ? Math.round(v / step) * step : v;
    }

    // --- drawing ---

    void render(GuiGraphics g, Sight s, Part picked, Part under, double mx, double my) {
        if (under != null && under != picked) outline(g, frame(s, under), Ui.fade(Ui.text(), 0.7f));
        float[][] c = frame(s, picked);
        if (c == null) return;
        Hold hot = hold != null ? hold : over(s, picked, mx, my);
        outline(g, c, Ui.gold());
        Strokes.line(g, c[5][0], c[5][1], c[4][0], c[4][1], 1, Ui.gold());
        g.flush();
        for (int i = 0; i < 4; i++) {
            boolean on = hot == Hold.SIZE && (hold != null || Math.hypot(mx - c[i][0], my - c[i][1]) < 4);
            Ui.disc(g, c[i][0], c[i][1], on ? 3.4f : 2.8f, Ui.deep(0xFF));
            Ui.disc(g, c[i][0], c[i][1], on ? 2.4f : 1.8f, on ? Ui.text() : Ui.gold());
        }
        Ui.disc(g, c[4][0], c[4][1], 3.4f, Ui.deep(0xFF));
        Ui.ring(g, c[4][0], c[4][1], 2.8f, 1.1f, 0, 360, hot == Hold.TURN ? Ui.text() : Ui.gold());
    }

    /** What is being changed, in numbers. */
    String amount() {
        V3 p = part.now(host.pose(), "facePos"), z = part.now(host.pose(), "faceSize");
        return switch (hold) {
            case MOVE -> Units.show("facePos", 0, p.x()) + "  " + Units.show("facePos", 1, p.y());
            case SIZE -> Units.show("faceSize", 0, z.x()) + "  " + Units.show("faceSize", 1, z.y());
            case TURN -> Units.show("facePos", 2, p.z());
        };
    }

    void outline(GuiGraphics g, Sight s, Part p) {
        outline(g, frame(s, p), Ui.fade(Ui.text(), 0.7f));
    }

    private static void outline(GuiGraphics g, float[][] c, int color) {
        if (c == null) return;
        for (int i = 0; i < 4; i++) {
            float[] a = c[i], b = c[(i + 1) % 4];
            Strokes.line(g, a[0], a[1], b[0], b[1], 1, color);
        }
        g.flush();
    }
}
