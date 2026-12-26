package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;

/**
 * The cameras of a scene seen from aside (D184): where each shot is taken from, which way it looks and how the camera
 * goes. A camera is picked with a click and pulled to another place.
 */
final class ShotMarks {
    private static final double LONG = 0.9;
    private static final double NEAR = 0.7;
    private static final float RADIUS = 7;

    private record Mark(Shots.Shot shot, JsonObject key, ShotKeys.View view, float x, float y) {}

    private final Handles.Host host;
    private final Projection screen;
    private final Eye eye;
    /** Picks a key and shows its moment. */
    private final Consumer<JsonObject> pick;

    private final Arrows arrows = new Arrows();
    private List<Mark> all = List.of();
    private JsonObject chosen;
    private Mark held;
    private boolean axis, moved;
    private double fromX, fromY;
    private V3 from = V3.ZERO;

    ShotMarks(Handles.Host host, Projection screen, Eye eye, Consumer<JsonObject> pick) {
        this.host = host;
        this.screen = screen;
        this.eye = eye;
        this.pick = pick;
    }

    private float[] spot(Screen s, V3 at) {
        V3 w = host.frame().toWorld(at);
        Projection.Spot p = screen.of(s.width, s.height, new Vec3(w.x(), w.y(), w.z()));
        return p.behind() ? null : new float[] {s.width / 2f + p.x(), s.height / 2f + p.y()};
    }

    private void find(Screen s) {
        all = new ArrayList<>();
        for (Shots.Shot shot : Shots.of(host.doc()))
            for (JsonObject k : shot.keys()) {
                ShotKeys.View v = eye.film(Shots.time(k));
                float[] p = v == null ? null : spot(s, v.pos());
                if (p == null || p[0] < 0 || p[1] < 0 || p[0] > s.width || p[1] > s.height) continue;
                Vec3 at = new Vec3(host.frame().toWorld(v.pos()).x(), host.frame().toWorld(v.pos()).y(), host.frame().toWorld(v.pos()).z());
                if (at.distanceTo(screen.eye()) < NEAR) continue; // one looks out of this very camera
                all.add(new Mark(shot, k, v, p[0], p[1]));
            }
    }

    private Mark at(double mx, double my) {
        Mark best = null;
        for (Mark m : all) // the beginning of a shot lies over its other points
            if (Math.hypot(mx - m.x, my - m.y) <= RADIUS + 2 && (best == null || m.key == m.shot.first())) best = m;
        return best;
    }

    private Mark chosen() {
        for (Mark m : all) if (m.key == chosen && !ShotKeys.follows(m.key)) return m;
        return null;
    }

    private Sight sight(Screen s) {
        return new PlaceSight(s, screen, host.frame());
    }

    boolean over(Screen s, double mx, double my) {
        Mark c = chosen();
        return at(mx, my) != null || c != null && arrows.over(sight(s), c.view.pos(), true, mx, my);
    }

    boolean busy() {
        return held != null;
    }

    boolean key(int code) {
        Mark c = chosen();
        return c != null && !c.key.has("target") && arrows.key(code);
    }

    boolean grab(Screen s, double mx, double my) {
        Mark c = chosen();
        axis = c != null && at(mx, my) == null && arrows.over(sight(s), c.view.pos(), true, mx, my);
        held = axis ? c : at(mx, my);
        if (held == null) return false;
        if (axis) arrows.take(sight(s), c.view.pos(), true, mx, my);
        else pick.accept(held.key);
        moved = false;
        fromX = mx;
        fromY = my;
        return true;
    }

    void drag(Screen s, double mx, double my) {
        JsonObject k = held.key;
        boolean follows = ShotKeys.follows(k);
        if (!moved) {
            if (Math.hypot(mx - fromX, my - fromY) < 2) return;
            moved = true;
            host.remember().run();
            from = follows ? Eye.vec(k, "offset", V3.ZERO) : held.view.pos();
            ShotKeys.View v = held.view;
            if (axis)
                arrows.begin(new Arrows.From(
                        from, new V3(v.pitch(), v.yaw(), v.roll()), new Place(V3.ZERO, Place.turn(V3.ZERO))));
        }
        if (axis) arrows.drag(k, mx, my);
        else {
            V3 by = way(s, mx, my);
            k.add(
                    follows ? "offset" : "pos",
                    SceneKeys.vec(from.x() + by.x(), from.y() + by.y(), from.z() + by.z()));
        }
        host.changed().run();
    }

    /** As far as the mouse went, at the distance of the camera that is pulled. */
    private V3 way(Screen s, double mx, double my) {
        AnchorFrame f = host.frame();
        V3 w = f.toWorld(held.view.pos());
        double far = new Vec3(w.x(), w.y(), w.z()).distanceTo(screen.eye());
        Vec3 a = screen.eye().add(screen.ray(fromX / s.width, fromY / s.height).scale(far));
        Vec3 b = screen.eye().add(screen.ray(mx / s.width, my / s.height).scale(far));
        V3 from = f.toLocal(new V3(a.x, a.y, a.z)), to = f.toLocal(new V3(b.x, b.y, b.z));
        return new V3(to.x() - from.x(), to.y() - from.y(), to.z() - from.z());
    }

    void release() {
        held = null;
        axis = false;
        arrows.release();
    }

    // --- drawing ---

    /** @param last the key of the camera that is picked, or null */
    void render(Screen s, GuiGraphics g, Font font, JsonObject last, double mx, double my) {
        chosen = last;
        find(s);
        Shots.Shot now = Shots.at(host.doc(), host.time());
        Mark over = held != null ? held : at(mx, my);
        for (Mark m : all) {
            boolean mine = now != null && m.shot.number() == now.number(), first = m.key == m.shot.first();
            boolean hot = over != null && over.key == m.key || m.key == chosen;
            if (first && !m.shot.still()) way(s, g, m.shot, mine);
            if (first || mine) film(s, g, m.view, hot ? 0xFFFFFFFF : Ui.fade(Ui.gold(), mine ? 0.9f : 0.4f));
        }
        for (Mark m : all) {
            boolean mine = now != null && m.shot.number() == now.number(), first = m.key == m.shot.first();
            boolean hot = over != null && over.key == m.key || m.key == chosen;
            int color = hot ? 0xFFFFFFFF : mine ? Ui.gold() : Ui.soft();
            if (!first) {
                CutPaint.point(g, m.x, m.y, mine ? Ui.gold() : Ui.muted(), m.key == chosen, hot);
                continue;
            }
            Ui.disc(g, m.x, m.y, RADIUS, Ui.deep(0xE6));
            Ui.ring(g, m.x, m.y, RADIUS, 1, 0, 360, color);
            Ui.centered(g, font, String.valueOf(m.shot.number()), m.x + 0.5f, m.y - 3.5f, color);
        }
        Mark c = chosen();
        if (c != null && (held == null || axis)) arrows.render(g, sight(s), c.view.pos(), true, mx, my);
    }

    /** The way of the camera through a shot. */
    private void way(Screen s, GuiGraphics g, Shots.Shot shot, boolean mine) {
        int a = Shots.time(shot.first()), b = Shots.time(shot.last());
        double step = Math.max(1, (b - a) / 40.0);
        float[] last = null;
        for (double t = a; t <= b + 0.01; t += step) {
            ShotKeys.View v = eye.film(Math.min(t, b));
            float[] p = v == null ? null : spot(s, v.pos());
            if (p != null && last != null)
                Strokes.line(g, last[0], last[1], p[0], p[1], 1.2f, Ui.fade(Ui.gold(), mine ? 0.9f : 0.35f));
            last = p;
        }
    }

    /** What gets into the picture: four lines from the camera and the frame they end at. */
    private void film(Screen s, GuiGraphics g, ShotKeys.View v, int color) {
        double p = Math.toRadians(v.pitch()), y = Math.toRadians(v.yaw());
        double cp = Math.cos(p), sp = Math.sin(p), cy = Math.cos(y), sy = Math.sin(y);
        double tall = Math.min(1.2, Math.tan(Math.toRadians(v.fov() / 2)) * LONG), wide = tall * 16 / 9;
        float[] eye = spot(s, v.pos());
        float[][] rim = new float[4][];
        for (int i = 0; i < 4; i++) {
            double r = i == 0 || i == 3 ? -wide : wide, u = i < 2 ? tall : -tall;
            rim[i] = spot(
                    s,
                    new V3(
                            v.pos().x() + LONG * cp * cy - r * sy + u * sp * cy,
                            v.pos().y() - LONG * sp + u * cp,
                            v.pos().z() + LONG * cp * sy + r * cy + u * sp * sy));
        }
        for (int i = 0; i < 4; i++) {
            float[] a = rim[i], b = rim[(i + 1) % 4];
            if (a == null) continue;
            if (eye != null) Strokes.line(g, eye[0], eye[1], a[0], a[1], 0.8f, color);
            if (b != null) Strokes.line(g, a[0], a[1], b[0], b[1], 1, color);
        }
    }

    /** The camera on its way while the scene plays. */
    void running(Screen s, GuiGraphics g, double time) {
        ShotKeys.View v = eye.film(time);
        float[] p = v == null ? null : spot(s, v.pos());
        if (p == null) return;
        film(s, g, v, 0xFFFFFFFF);
        Ui.disc(g, p[0], p[1], RADIUS, Ui.deep(0xE6));
        Icon.CAMERA.draw(g, p[0], p[1], 9, 0, Ui.gold(), false);
    }
}
