package dev.mce.client.anim;

import dev.mce.data.model.Figure;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/**
 * The box of a body as a woman's body (D217), nearly as plain as a box: its sides are cut only where the
 * form breaks, at the bust, the waist and the ends. A corner keeps its place on the picture, so any skin, its outer layer
 * and armour fit as they are. It is moved by where it is alone: sides that share an edge still share it.
 */
final class Contour {
    /** Where the sides are cut, in pixels from the neck; the bust is between the second and the last but one. */
    private static final float[] CUTS = {0, 1, 2.6f, 4.2f, 6, 12};
    /** How far it stands out at each cut, of its whole depth. */
    private static final float[] DEEP = {0, 0, 0.7f, 1, 0, 0};
    /** Where the front and the back are cut from one side to the other, and how much of the bust is left there. */
    private static final float[] ACROSS = {0, 0.22f, 0.5f, 0.78f, 1}, ROUND = {0.45f, 1, 0.85f, 1, 0.45f};

    private static final float[] WHOLE = {0, 1};

    private static final float WAIST = 0.8f, HIPS = 0.35f;
    /** How much narrower each shoulder is; the arms go with them and hang a little lower. */
    static final float SHOULDERS = 0.6f, LOWER = 0.5f;
    /** The body is a little thinner than the arms, whose fronts would flicker with it otherwise. */
    private static final float THINNER = 0.1f;

    private final ModelPart.Cube box;
    private final Figure figure;
    private final float cx, cz, hx;

    private Contour(ModelPart.Cube box, Figure figure) {
        this.box = box;
        this.figure = figure;
        cx = (box.minX + box.maxX) / 2;
        cz = (box.minZ + box.maxZ) / 2;
        hx = (box.maxX - box.minX) / 2;
    }

    /** Adds the sides of one box; {@code joint} is where the spine bends, the part above it moves. */
    static void add(List<Fold.Side> to, ModelPart.Cube box, Figure figure, float joint) {
        Contour c = new Contour(box, figure);
        for (ModelPart.Polygon p : box.polygons) c.side(to, p, joint);
    }

    private void side(List<Fold.Side> to, ModelPart.Polygon p, float joint) {
        boolean down = p.vertices[0].pos.y() < p.vertices[3].pos.y(), flat = Math.abs(p.normal.y()) > 0.5f;
        float[] columns = Math.abs(p.normal.x()) > 0.5f ? WHOLE : ACROSS;
        for (int i = 0; i + 1 < (flat ? 2 : CUTS.length); i++) {
            float a = flat ? 0 : CUTS[i] / 12, b = flat ? 1 : CUTS[i + 1] / 12;
            boolean upper = flat ? p.vertices[0].pos.y() < joint : b <= 0.5f;
            float t0 = down ? a : 1 - b, t1 = down ? b : 1 - a;
            for (int c = 0; c + 1 < columns.length; c++) {
                float s0 = columns[c], s1 = columns[c + 1];
                Fold.Point[] at = {at(p, s0, t0, joint), at(p, s1, t0, joint), at(p, s1, t1, joint), at(p, s0, t1, joint)};
                to.add(new Fold.Side(at, normal(at, p.normal), upper));
            }
        }
    }

    /** A place on a side; s goes from its first corner to the second, t to the last. */
    private Fold.Point at(ModelPart.Polygon p, float s, float t, float joint) {
        ModelPart.Vertex[] v = p.vertices;
        float x = mix(v[0].pos.x(), v[1].pos.x(), v[2].pos.x(), v[3].pos.x(), s, t);
        float y = mix(v[0].pos.y(), v[1].pos.y(), v[2].pos.y(), v[3].pos.y(), s, t);
        float z = mix(v[0].pos.z(), v[1].pos.z(), v[2].pos.z(), v[3].pos.z(), s, t);
        float u = mix(v[0].u, v[1].u, v[2].u, v[3].u, s, t), w = mix(v[0].v, v[1].v, v[2].v, v[3].v, s, t);
        float high = 12 * (y - box.minY) / (box.maxY - box.minY);
        boolean front = z < cz;
        float bust = front ? figure.bust * between(CUTS, DEEP, high) * between(ACROSS, ROUND, (x - box.minX) / hx / 2) : 0;
        return new Fold.Point(
                x - (x - cx) / hx * narrow(high),
                y,
                z + (front ? THINNER : -THINNER) - bust,
                u,
                w,
                Math.abs(y - joint) < 0.01f);
    }

    private static float between(float[] at, float[] value, float x) {
        int i = 1;
        while (i < at.length - 1 && x > at[i]) i++;
        return value[i - 1] + (value[i] - value[i - 1]) * Math.clamp((x - at[i - 1]) / (at[i] - at[i - 1]), 0, 1);
    }

    /** How much of each half is missing: straight from the shoulders to the waist and from there to the hips. */
    private static float narrow(float y) {
        return y < 6 ? SHOULDERS + (WAIST - SHOULDERS) * y / 6 : WAIST + (HIPS - WAIST) * (y - 6) / 6;
    }

    private static float mix(float a, float b, float c, float d, float s, float t) {
        return (a + (b - a) * s) * (1 - t) + (d + (c - d) * s) * t;
    }

    private static Vector3f normal(Fold.Point[] p, Vector3f was) {
        Vector3f a = new Vector3f(p[2].x() - p[0].x(), p[2].y() - p[0].y(), p[2].z() - p[0].z());
        Vector3f b = new Vector3f(p[3].x() - p[1].x(), p[3].y() - p[1].y(), p[3].z() - p[1].z());
        Vector3f n = a.cross(b);
        if (n.lengthSquared() < 1e-8f) return new Vector3f(was);
        n.normalize();
        if (n.dot(was) < 0) n.negate();
        return n.add(was).normalize(); // halfway: the light on it breaks softly
    }
}
