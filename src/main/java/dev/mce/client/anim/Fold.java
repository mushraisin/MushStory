package dev.mce.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mce.data.model.Figure;
import dev.mce.client.light.BodyBoxes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A model part that bends in the middle (D26): an elbow, a knee, the spine. Every side of its boxes is
 * cut in two and both halves share the same seam, which lies on the line that halves the angle, like
 * a bent pipe. So there is no hole, no overlap, and the limb keeps its length and thickness. The
 * texture is the one the part has, whatever the skin or armour.
 */
public final class Fold {
    /** What our mixin adds to every model part. */
    public interface Holder {
        /** Bends the part; null straightens it. {@code upper} moves the top half instead of the bottom one. */
        void mce$fold(Vector3f turn, boolean upper);

        /** Gives the part another form, also while it is straight (D217, D218). */
        void mce$form(Form form);

        Form mce$form();

        /** The bend now, or null when the part is straight. */
        Fold mce$fold();
    }

    /** @param upper as in {@link Holder#mce$fold} */
    public record Form(Figure figure, float wide, float tall, boolean upper) {
        public static final Form PLAIN = new Form(Figure.USUAL, 1, 1, false);

        public boolean plain() {
            return figure == Figure.USUAL && wide == 1 && tall == 1;
        }
    }

    /** How much a sharp corner may stick out, so a fully bent elbow does not turn into a spike. */
    private static final float CORNER = 1.45f;

    private static final float PIXEL = 1 / 16f;

    /** No bend at all. */
    public static final Vector3f STRAIGHT = new Vector3f();

    /** A corner of a side: {@code seam} ones lie on the cut, the others move with their half. */
    record Point(float x, float y, float z, float u, float v, boolean seam) {}

    record Side(Point[] points, Vector3f normal, boolean moves) {}

    private final List<Side> sides = new ArrayList<>();
    private final boolean upper;
    private final Vector3f joint;

    private final Quaternionf turn = new Quaternionf(), middle = new Quaternionf();
    private final Vector3f axis = new Vector3f();
    private float stretch = 1;
    private final Vector3f at = new Vector3f(), normal = new Vector3f();

    private Fold(Vector3f joint, boolean upper) {
        this.joint = joint;
        this.upper = upper;
    }

    /** Null when the part has nothing that can be cut. */
    public static Fold of(List<ModelPart.Cube> cubes, boolean upper, Form form) {
        Fold fold = null;
        for (ModelPart.Cube c : cubes) {
            if (fold == null && c.maxY - c.minY > 1) {
                fold = new Fold(
                        new Vector3f((c.minX + c.maxX) / 2, (c.minY + c.maxY) / 2, (c.minZ + c.maxZ) / 2), upper);
            }
        }
        if (fold == null) return null;
        for (ModelPart.Cube c : cubes) {
            if (form.figure != Figure.USUAL) Contour.add(fold.sides, c, form.figure, fold.joint.y);
            else for (ModelPart.Polygon p : c.polygons) fold.cut(p);
        }
        if (form.wide != 1 || form.tall != 1) fold.grow(form);
        return fold;
    }

    /** Longer or shorter from where the part hangs; the picture on it goes along. */
    private void grow(Form f) {
        joint.mul(f.wide, f.tall, f.wide);
        for (Side s : sides)
            for (int i = 0; i < s.points.length; i++) {
                Point p = s.points[i];
                s.points[i] = new Point(p.x * f.wide, p.y * f.tall, p.z * f.wide, p.u, p.v, p.seam);
            }
    }

    private void cut(ModelPart.Polygon p) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE, y = joint.y;
        for (ModelPart.Vertex v : p.vertices) {
            low = Math.min(low, v.pos.y());
            high = Math.max(high, v.pos.y());
        }
        if (low < y - 0.01f && high > y + 0.01f) {
            sides.add(half(p, true));
            sides.add(half(p, false));
        } else {
            Point[] all = new Point[p.vertices.length];
            for (int i = 0; i < all.length; i++) all[i] = point(p.vertices[i]);
            sides.add(new Side(all, p.normal, (high <= y + 0.01f) == upper));
        }
    }

    private static Point point(ModelPart.Vertex v) {
        return new Point(v.pos.x(), v.pos.y(), v.pos.z(), v.u, v.v, false);
    }

    private Side half(ModelPart.Polygon p, boolean top) {
        int n = p.vertices.length;
        Point[] out = new Point[n];
        for (int i = 0; i < n; i++) {
            ModelPart.Vertex v = p.vertices[i];
            if (v.pos.y() < joint.y == top) {
                out[i] = point(v);
                continue;
            }
            ModelPart.Vertex over = v; // the corner right above or below this one
            for (ModelPart.Vertex o : p.vertices) {
                boolean across = o.pos.y() < joint.y == top;
                if (across && Math.abs(o.pos.x() - v.pos.x()) + Math.abs(o.pos.z() - v.pos.z()) < 0.01f) over = o;
            }
            float part = over == v ? 0 : (joint.y - v.pos.y()) / (over.pos.y() - v.pos.y());
            out[i] = new Point(
                    v.pos.x(), joint.y, v.pos.z(), v.u + (over.u - v.u) * part, v.v + (over.v - v.v) * part, true);
        }
        return new Side(out, p.normal, top == upper);
    }

    public void turn(Vector3f r) {
        turn.rotationZYX(r.z, r.y, r.x);
        new Quaternionf().slerp(turn, 0.5f, middle);
        Vector3f down = new Vector3f(0, 1, 0), bent = turn.transform(new Vector3f(down));
        down.cross(bent, axis);
        float sin = axis.length(), angle = (float) Math.atan2(sin, down.dot(bent));
        if (sin < 1e-3f) axis.set(1, 0, 0);
        else axis.div(sin);
        stretch = Math.min(CORNER, 1 / Math.max(0.01f, (float) Math.cos(angle / 2)));
    }

    /** Where a corner goes, from the joint. */
    private Vector3f place(Point p, boolean moves, Vector3f out) {
        out.set(p.x, p.y, p.z).sub(joint);
        if (p.seam) {
            float along = out.dot(axis);
            out.mul(stretch).add(axis.x * along * (1 - stretch), 0, axis.z * along * (1 - stretch));
            middle.transform(out);
        } else if (moves) {
            turn.transform(out);
        }
        return out.add(joint);
    }

    public void render(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
        PoseStack.Pose last = pose.last();
        Matrix4f matrix = last.pose();
        for (int i = 0; i < sides.size(); i++) { // every frame for every limb: nothing new is made here
            Side side = sides.get(i);
            normal.set(side.normal);
            if (side.moves) turn.transform(normal);
            last.transformNormal(normal, normal);
            for (Point p : side.points) {
                place(p, side.moves, at).mul(PIXEL);
                matrix.transformPosition(at);
                out.addVertex(at.x, at.y, at.z, color, p.u, p.v, overlay, light, normal.x, normal.y, normal.z);
            }
        }
    }

    /** Its two halves as they are now, for the shadows. */
    public void boxes(PoseStack pose) {
        for (boolean moves : new boolean[] {false, true}) {
            Vector3f low = new Vector3f(Float.MAX_VALUE), high = new Vector3f(-Float.MAX_VALUE);
            for (Side s : sides)
                if (s.moves == moves)
                    for (Point p : s.points) {
                        low.min(at.set(p.x, p.y, p.z));
                        high.max(at);
                    }
            if (low.x > high.x) continue;
            pose.pushPose();
            if (moves) follow(pose);
            BodyBoxes.part(pose.last().pose(), low.x * PIXEL, low.y * PIXEL, low.z * PIXEL, high.x * PIXEL, high.y * PIXEL, high.z * PIXEL);
            pose.popPose();
        }
    }

    /** Moves the pose to the half that bends, for an item in the hand. */
    public void follow(PoseStack pose) {
        pose.translate(joint.x * PIXEL, joint.y * PIXEL, joint.z * PIXEL);
        pose.mulPose(turn);
        pose.translate(-joint.x * PIXEL, -joint.y * PIXEL, -joint.z * PIXEL);
    }
}
