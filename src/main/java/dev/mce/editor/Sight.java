package dev.mce.editor;

import org.joml.Vector3f;

/** How a body is seen in a pose editor (D45), so that the same handles work on a figure and in a scene. */
interface Sight {
    /** Where a point of the model is on the screen, or null when it is behind the eye. */
    float[] spot(Vector3f model);

    /** A point of the line that goes through the mouse into the picture, in model space. */
    Vector3f from(double mx, double my);

    /** Where that line goes, one long. */
    Vector3f way(double mx, double my);

    /** The way the picture is looked at in this point. */
    default Vector3f way(Vector3f model) {
        float[] p = spot(model);
        return p == null ? new Vector3f(0, 0, 1) : way(p[0], p[1]);
    }

    /** How many units of the screen one pixel of the model takes there. */
    default float scale(Vector3f model) {
        Vector3f way = way(model), side = new Vector3f(way).cross(Math.abs(way.y) < 0.9f ? UP : SIDE);
        float[] a = spot(model), b = spot(side.normalize().add(model));
        return a == null || b == null ? 1 : Math.max(0.01f, (float) Math.hypot(a[0] - b[0], a[1] - b[1]));
    }

    Vector3f UP = new Vector3f(0, 1, 0), SIDE = new Vector3f(1, 0, 0);
}
