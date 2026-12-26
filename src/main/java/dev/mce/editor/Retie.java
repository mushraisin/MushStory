package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.PropPath;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Ties a thing to somebody or lets it go without moving it (D52): only what its numbers are counted from
 * changes. An item that goes into a hand sits there the way held items do.
 */
record Retie(Handles.Host host, Supplier<PropPath.Ties> ties) {
    private static final Set<String> TIES = Set.of("on", "at", "block");

    static boolean about(String field) {
        return TIES.contains(field);
    }

    /** {@code to} is null to take the field away. */
    void set(String path, JsonObject key, String field, JsonElement to) {
        host.remember().run();
        int track = Integer.parseInt(path.substring(path.indexOf('[') + 1, path.indexOf(']')));
        String id = SceneKeys.track(host.doc(), track).get("target").getAsString();
        int time = SceneKeys.number(key, "t");
        var before = host.line().props().at(id, time, now(time));
        if (to == null) key.remove(field);
        else key.add(field, to);
        if (field.equals("on") && to == null) key.remove("at"); // a place on nobody
        if (field.equals("on")) key.remove("block");
        if (field.equals("block")) for (String f : new String[] {"on", "at"}) key.remove(f);
        host.changed().run();
        Prop prop = host.line().props().all().stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .orElse(null);
        if (prop == null || before.isEmpty()) return;
        if (prop.item().isPresent()
                && key.has("at")
                && key.get("at").getAsString().endsWith("hand")) {
            key.remove("pos");
            key.remove("rot");
        } else {
            Place there = host.line()
                    .props()
                    .tie(id, time, now(time))
                    .inside(before.get().origin());
            V3 pivot = prop.turnsAround(), way = new Place(V3.ZERO, there.turn()).point(pivot);
            V3 rot = Place.angles(there.turn(), V3.ZERO), at = there.pos();
            key.add(
                    "pos",
                    SceneKeys.vec(
                            at.x() - pivot.x() + way.x(), at.y() - pivot.y() + way.y(), at.z() - pivot.z() + way.z()));
            key.add("rot", SceneKeys.vec(rot.x(), rot.y(), rot.z()));
        }
        host.changed().run();
    }

    /** At the time mark the bodies stand as they are seen, elsewhere about so. */
    private PropPath.Ties now(int time) {
        return time == host.time() ? ties.get() : host.line().props().rough();
    }
}
