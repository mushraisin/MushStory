package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Projection;
import dev.mce.data.model.Contact;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.PropPath;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** Arrows at the place of a picked event (D61): an effect, particles, a block, what a hand touches, a sound. */
final class EventSpot {
    private static final Set<String> PLACED =
            Set.of("effect", "particle", "block", "touch", "move", "walk", "teleport", "door");

    private final Handles.Host host;
    private final Projection screen;
    private final Supplier<PropPath.Ties> ties;
    private final Arrows arrows = new Arrows();
    private JsonObject key;
    private boolean held, moved;
    private double fromX, fromY;

    EventSpot(Handles.Host host, Projection screen, Supplier<PropPath.Ties> ties) {
        this.host = host;
        this.screen = screen;
        this.ties = ties;
    }

    /** @param key the picked key of the scene, or null */
    void show(JsonObject picked) {
        JsonObject inside = KeyLines.placed(picked), key = inside != null ? inside : picked;
        if (key != this.key && !held) this.key = key;
    }

    private String action() {
        String field = key.has("action") ? "action" : "type";
        return key.has(field) ? key.get(field).getAsString() : "";
    }

    /** Whether this event has a place that can be pulled. */
    private boolean placed() {
        if (key == null || host.line() == null) return false;
        if (action().equals("effect")) return true; // without numbers it is right at its middle
        return key.has("pos") && (PLACED.contains(action()) || key.has("sound"));
    }

    /** What the numbers are counted from: the scene, or the one the effect is on. */
    private Optional<Place> tie() {
        if (!action().equals("effect") || !key.has("on")) return Optional.of(Place.HERE);
        String on = key.get("on").getAsString();
        double time = Math.max(host.time(), SceneKeys.number(key, "t"));
        Optional<Contact> at = key.has("at")
                ? Arrays.stream(Contact.values())
                        .filter(c -> c.id.equals(key.get("at").getAsString()))
                        .findFirst()
                : Optional.empty();
        return ties.get()
                .body(on, at, time)
                .or(() -> host.line().props().at(on, time, ties.get()).map(PropPath.Seen::origin));
    }

    private V3 pos() {
        if (!key.has("pos")) return V3.ZERO;
        var a = key.getAsJsonArray("pos");
        return new V3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private Optional<V3> at() {
        if (!placed()) return Optional.empty();
        // the arrows of a block stand in its middle
        V3 p = pos(), mid = action().equals("block") ? new V3(p.x(), p.y() + 0.5, p.z()) : p;
        return tie().map(t -> t.point(mid));
    }

    private Sight sight(Screen s) {
        return new PlaceSight(s, screen, host.frame());
    }

    boolean over(Screen s, double mx, double my) {
        return at().filter(a -> arrows.over(sight(s), a, true, mx, my)).isPresent();
    }

    boolean busy() {
        return held;
    }

    boolean grab(Screen s, double mx, double my) {
        if (!over(s, mx, my)) return false;
        arrows.take(sight(s), at().orElseThrow(), true, mx, my);
        held = true;
        moved = false;
        fromX = mx;
        fromY = my;
        return true;
    }

    void drag(double mx, double my) {
        if (!moved) {
            if (Math.hypot(mx - fromX, my - fromY) < 2) return;
            moved = true;
            host.remember().run();
            arrows.begin(new Arrows.From(pos(), V3.ZERO, tie().orElse(Place.HERE)));
        }
        arrows.drag(key, mx, my);
        if (action().equals("block")) {
            V3 p = pos();
            key.add("pos", SceneKeys.vec(Math.round(p.x()), Math.round(p.y()), Math.round(p.z())));
        }
        host.changed().run();
    }

    void release() {
        held = false;
        arrows.release();
    }

    void render(Screen s, GuiGraphics g, double mx, double my) {
        at().ifPresent(a -> arrows.render(g, sight(s), a, true, mx, my));
    }
}
