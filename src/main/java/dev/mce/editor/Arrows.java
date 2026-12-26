package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Mods;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Arrows and rings at the picked thing or character of a scene (D52), the same as at a bone: G shows the
 * arrows that move it, R the rings that turn it. A character only turns around, a thing any way.
 */
final class Arrows {
    /** The state something is pulled from: its numbers, and what they are counted from. */
    record From(V3 pos, V3 rot, Place tie) {}

    private boolean turning;
    private Gizmo grip;
    private int axis = Gizmo.NONE;
    private From from;
    private V3 last;
    private float angle;
    private double lastX, lastY;
    private final Vector3f way = new Vector3f();

    boolean key(int code) {
        if (code != GLFW.GLFW_KEY_R && code != GLFW.GLFW_KEY_G) return false;
        turning = code == GLFW.GLFW_KEY_R;
        return true;
    }

    boolean busy() {
        return from != null;
    }

    void release() {
        from = null;
        axis = Gizmo.NONE;
    }

    private Gizmo gizmo(Sight sight, V3 at, boolean thing) {
        boolean all = thing || !turning;
        Vector3f x = all ? new Vector3f(1, 0, 0) : null, z = all ? new Vector3f(0, 0, 1) : null;
        Vector3f middle = new Vector3f((float) at.x(), (float) at.y(), (float) at.z());
        return new Gizmo(sight, middle, new Vector3f[] {x, new Vector3f(0, 1, 0), z}, turning);
    }

    /** The handle in the middle belongs to the round mark; rings and arrows are for here. */
    private int over(Gizmo g, double mx, double my) {
        int at = g.over(mx, my);
        return at == Gizmo.FREE ? Gizmo.NONE : at;
    }

    boolean over(Sight sight, V3 at, boolean thing, double mx, double my) {
        return over(gizmo(sight, at, thing), mx, my) != Gizmo.NONE;
    }

    void take(Sight sight, V3 at, boolean thing, double mx, double my) {
        grip = gizmo(sight, at, thing);
        axis = over(grip, mx, my);
        lastX = mx;
        lastY = my;
        angle = 0;
        way.zero();
    }

    void begin(From state) {
        from = state;
        last = state.rot;
    }

    /** Writes the new numbers into the key. */
    void drag(JsonObject key, double mx, double my) {
        float fine = Mods.shift() ? 0.2f : 1;
        if (grip.turns()) angle += grip.turned(axis, lastX, lastY, mx, my) * fine;
        else way.add(grip.moved(axis, lastX, lastY, mx, my).mul(fine));
        lastX = mx;
        lastY = my;
        if (grip.turns()) {
            double by = Mods.ctrl() ? Math.round(angle / 15) * 15 : angle;
            Vector3f a = grip.axes()[axis];
            Quaternionf now = new Quaternionf()
                    .rotationAxis((float) Math.toRadians(by), a)
                    .mul(from.tie.turn())
                    .mul(Place.turn(from.rot));
            last = Place.angles(from.tie.inside(now), last);
            key.add("rot", SceneKeys.vec(last.x(), last.y(), last.z()));
            return;
        }
        V3 by = from.tie.back(new V3(way.x, way.y, way.z));
        double[] to = {from.pos.x() + by.x(), from.pos.y() + by.y(), from.pos.z() + by.z()};
        if (Mods.ctrl()) for (int i = 0; i < 3; i++) to[i] = Math.round(to[i] * 4) / 4.0;
        key.add("pos", SceneKeys.vec(to));
    }

    void render(GuiGraphics g, Sight sight, V3 at, boolean thing, double mx, double my) {
        Gizmo now = gizmo(sight, at, thing);
        now.render(g, busy() ? axis : over(now, mx, my), busy());
    }
}
