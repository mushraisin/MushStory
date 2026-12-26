package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Reach;
import dev.mce.runtime.anim.Touches;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;

/** Two marks in the picture for one answer of a choice (D50): where the hand goes and where it stands. */
final class AnswerMarks {
    /** So near a thing the hand holds on to it and goes where it goes. */
    private static final double NEAR = 0.45;

    private static final float RADIUS = 8;

    private enum Mark {
        HAND,
        SPOT
    }

    private final Handles.Host host;
    private final Projection screen;
    /** How everybody stood in the last frame. */
    Map<String, Touches.Body> bodies = Map.of();
    /** The answer that is worked on, or null. */
    JsonObject answer;

    private Mark held;
    private boolean moved;
    private double fromX, fromY;
    private V3 start;

    AnswerMarks(Handles.Host host, Projection screen) {
        this.host = host;
        this.screen = screen;
    }

    /** Where a hand of the player is now, in the scene. */
    Optional<V3> palm(String hand) {
        return Optional.ofNullable(bodies.get("player"))
                .map(b -> b.toScene(Reach.palm(b.pose(), !hand.equals("left"))));
    }

    void spot(JsonObject a, V3 at) {
        a.add("spot", SceneKeys.vec(at.x(), at.y(), at.z()));
    }

    private V3 place(Mark m) {
        if (answer == null) return null;
        if (m == Mark.HAND)
            return Answers.hand(answer).isEmpty()
                    ? null
                    : palm(Answers.hand(answer)).orElse(null);
        if (!answer.has("spot") || !answer.get("spot").isJsonArray()) return null;
        var p = answer.getAsJsonArray("spot");
        return new V3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
    }

    private float[] on(Screen s, Mark m) {
        V3 at = place(m);
        if (at == null) return null;
        V3 w = host.frame().toWorld(at);
        Projection.Spot p = screen.of(s.width, s.height, new Vec3(w.x(), w.y(), w.z()));
        // the card of the answer lies on its place, so the mark is over it
        return p.behind()
                ? null
                : new float[] {s.width / 2f + p.x(), s.height / 2f + p.y() - (m == Mark.SPOT ? 20 : 0)};
    }

    private Mark over(Screen s, double mx, double my) {
        for (Mark m : Mark.values()) {
            float[] p = on(s, m);
            if (p != null && Math.hypot(mx - p[0], my - p[1]) < RADIUS + 1) return m;
        }
        return null;
    }

    boolean grab(Screen s, double mx, double my) {
        held = over(s, mx, my);
        if (held == null) return false;
        fromX = mx;
        fromY = my;
        moved = false;
        start = place(held);
        return true;
    }

    void release() {
        held = null;
    }

    boolean drag(Screen s, double mx, double my) {
        if (held == null || answer == null) return false;
        if (!moved && Math.hypot(mx - fromX, my - fromY) < 2) return true;
        if (!moved) host.remember().run();
        moved = true;
        V3 w = host.frame().toWorld(start);
        Vec3 at = new Vec3(w.x(), w.y(), w.z()), out = at.subtract(screen.eye());
        Vec3 to = at.add(across(s, mx, my, out).subtract(across(s, fromX, fromY, out)));
        V3 now = host.frame().toLocal(new V3(to.x, to.y, to.z));
        if (held == Mark.SPOT) spot(answer, now);
        else reach(answer, Answers.hand(answer), now, NEAR);
        host.changed().run();
        return true;
    }

    /** Over the plane that stands across the view: what is pulled stays under the mouse. */
    private Vec3 across(Screen s, double mx, double my, Vec3 out) {
        Vec3 ray = screen.ray(mx / s.width, my / s.height);
        return ray.scale(out.length() / Math.max(0.2, ray.dot(out.normalize())));
    }

    /** A hand begins at the nearest thing it can take, or in front of the body. */
    void begin(JsonObject a, String hand) {
        Touches.Body me = bodies.get("player");
        if (me == null) return;
        double yaw = Math.toRadians(me.yaw()), side = hand.equals("left") ? -0.2 : 0.2;
        double x = 0.55 * Math.cos(yaw) - side * Math.sin(yaw), z = 0.55 * Math.sin(yaw) + side * Math.cos(yaw);
        V3 front = new V3(me.feet().x() + x, me.feet().y() + 1.1, me.feet().z() + z);
        reach(a, hand, front, 1);
        Answers.lean(a, true)
                .filter(l -> l.has("to"))
                .ifPresent(l -> l.add("offset", SceneKeys.vec(-0.08, 0.05, 0))); // on it, not at a side of it
    }

    private void reach(JsonObject a, String hand, V3 at, double near) {
        String thing = "";
        V3 by = at;
        Touches.Body me = bodies.get("player");
        if (host.doc().has("props") && host.line() != null && me != null) {
            var things = host.line().props();
            for (var e : host.doc().getAsJsonArray("props")) {
                String id = e.getAsJsonObject().get("id").getAsString();
                V3 p = things.middle(id, host.time(), things.rough()).orElse(null);
                if (p == null) continue;
                double x = at.x() - p.x(),
                        y = at.y() - p.y(),
                        z = at.z() - p.z(),
                        far = Math.sqrt(x * x + y * y + z * z);
                if (far >= near) continue;
                near = far;
                thing = id;
                double yaw = Math.toRadians(me.yaw()), c = Math.cos(yaw), n = Math.sin(yaw); // as the body sees it
                by = new V3(x * c + z * n, y, z * c - x * n);
            }
        }
        Answers.reach(a, hand, thing, by);
    }

    void render(Screen s, GuiGraphics g, double mx, double my) {
        Mark hot = held != null ? held : over(s, mx, my);
        for (Mark m : Mark.values()) {
            float[] p = on(s, m);
            if (p == null) continue;
            int color = m == hot ? Ui.gold() : Ui.text();
            Ui.disc(g, p[0], p[1], RADIUS, Ui.deep(0xE6));
            Ui.ring(g, p[0], p[1], RADIUS, 1, 0, 360, color);
            (m == Mark.HAND ? Icon.BONE : Icon.MOVE).draw(g, p[0], p[1], 9, 0, color, false);
        }
    }
}
