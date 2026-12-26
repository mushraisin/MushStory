package dev.mce.runtime.timeline;

import dev.mce.data.model.Contact;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Prop;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Where the things of a scene are (D35). Immutable, a part of {@link SceneTimeline}. */
public final class SceneProps {
    private static final int DEEP = 6; // a thing on a thing on a thing...

    /** Where an actor of the scene stands. */
    interface Actors {
        Optional<Pose> at(String id, double time);
    }

    private final Map<String, Prop> defs = new HashMap<>();
    private final Map<String, PropPath> paths = new HashMap<>();
    /** Without posed bodies: hands are about where they hang. Good enough to look at or to walk along. */
    private final PropPath.Ties rough;

    SceneProps(SceneDef scene, Map<String, List<TrackKey.Prop>> keys, Map<String, List<Double>> curves, Actors actors) {
        for (Prop p : scene.props()) {
            defs.put(p.id(), p);
            List<TrackKey.Prop> own = keys.getOrDefault(p.id(), List.of());
            if (own.isEmpty()) continue;
            own.sort(Comparator.comparingInt(TrackKey::t));
            paths.put(p.id(), new PropPath(p, own, curves));
        }
        rough = new PropPath.Ties() {
            @Override
            public Optional<Place> body(String who, Optional<Contact> at, double time) {
                return actors.at(who, time).map(p -> {
                    V3 up = new V3(0, at.isEmpty() ? 0 : at.get().hand() ? 0.75 : 1.4, 0);
                    Place feet = new Place(p.pos(), Place.turn(new V3(0, p.yaw(), 0)));
                    return feet.then(new Place(up, Place.HERE.turn()));
                });
            }

            @Override
            public V3 top(V3 block) {
                return new V3(block.x(), block.y() + 1, block.z());
            }
        };
    }

    public boolean has(String id) {
        return defs.containsKey(id);
    }

    public java.util.Collection<Prop> all() {
        return defs.values();
    }

    /** Where a thing is; empty for one without keys. */
    public Optional<PropPath.Seen> at(String id, double time, PropPath.Ties ties) {
        return at(id, time, ties, 0);
    }

    private Optional<PropPath.Seen> at(String id, double time, PropPath.Ties ties, int depth) {
        PropPath path = paths.get(id);
        if (path == null || depth > DEEP) return Optional.empty();
        Prop prop = defs.get(id);
        return Optional.of(path.at(time, k -> tie(prop, k, time, ties, depth)));
    }

    private Place tie(Prop prop, TrackKey.Prop k, double time, PropPath.Ties ties, int depth) {
        if (k.block().isPresent()) return new Place(ties.top(k.block().get()), Place.HERE.turn());
        if (k.on().isPresent()) {
            String on = k.on().get();
            return (has(on) ? at(on, time, ties, depth + 1).map(PropPath.Seen::origin) : ties.body(on, k.at(), time))
                    .orElse(Place.HERE);
        }
        // blocks of the world count from where they stand
        return prop.blocks().map(b -> new Place(b.origin(), Place.HERE.turn())).orElse(Place.HERE);
    }

    // --- for the editor ---

    public PropPath.Ties rough() {
        return rough;
    }

    /** What a thing is tied to at a moment. */
    public Place tie(String id, double time, PropPath.Ties ties) {
        return key(id, time).map(k -> tie(defs.get(id), k, time, ties, 0)).orElse(Place.HERE);
    }

    /** The state of a thing at a moment, written as a key. */
    public Optional<TrackKey.Prop> key(String id, double time) {
        return Optional.ofNullable(paths.get(id)).map(p -> p.key(time));
    }

    public Optional<V3> middle(String id, double time, PropPath.Ties ties) {
        return at(id, time, ties).map(s -> s.origin().point(defs.get(id).turnsAround()));
    }

    /** A thing is tied to somebody right now. */
    boolean with(String id, double time, String who) {
        return key(id, time).flatMap(TrackKey.Prop::on).filter(who::equals).isPresent();
    }

    /** For somebody who goes along with a thing: on a cart, on a lift. */
    Optional<Pose> stance(String id, double time) {
        return at(id, time, rough)
                .map(s -> new Pose(s.origin().pos(), 0, s.origin().yaw(), 0, 0, Enums.Perspective.THIRD));
    }

    /** What a camera looks at. */
    Optional<V3> middle(String id, double time) {
        return middle(id, time, rough);
    }
}
