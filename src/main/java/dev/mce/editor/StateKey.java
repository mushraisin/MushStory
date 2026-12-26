package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import dev.mce.runtime.timeline.Pose;
import dev.mce.runtime.timeline.PropPath;
import dev.mce.runtime.timeline.SceneTimeline;

/** How a character or a thing of a scene is at a moment, to make a key of it. */
record StateKey(V3 pos, V3 rot, V3 scale, Place tie) {
    static StateKey of(SceneTimeline line, String id, boolean thing, int time, PropPath.Ties ties) {
        if (thing) {
            TrackKey.Prop now = line.props().key(id, time).orElseThrow();
            return new StateKey(now.pos(), now.rot(), now.scale(), line.props().tie(id, time, ties));
        }
        Pose own = line.own(id, time).orElseThrow();
        float yaw = line.leader(id, time).map(Pose::yaw).orElse(0f);
        return new StateKey(
                own.pos(), new V3(own.pitch(), own.yaw(), 0), V3.ZERO, new Place(V3.ZERO, Place.turn(new V3(0, yaw, 0))));
    }

    /** The key at the moment; made like the one before it when there is none. */
    JsonObject put(JsonObject scene, SceneTimeline line, int track, String id, boolean thing, int time) {
        int have = SceneKeys.keyAt(scene, track, time);
        if (have >= 0) return SceneKeys.key(scene, track, have);
        JsonArray keys = SceneKeys.keys(scene, track);
        JsonObject like = keys.isEmpty() ? new JsonObject() : keys.get(0).getAsJsonObject();
        for (JsonElement e : keys)
            if (SceneKeys.number(e.getAsJsonObject(), "t") <= time) like = e.getAsJsonObject();
        JsonObject key = like.deepCopy();
        key.addProperty("t", time);
        key.add("pos", SceneKeys.vec(pos.x(), pos.y(), pos.z()));
        if (thing || key.has("rot")) key.add("rot", SceneKeys.vec(rot.x(), rot.y(), rot.z()));
        if (thing && !scale.equals(new V3(1, 1, 1))) key.add("scale", SceneKeys.vec(scale.x(), scale.y(), scale.z()));
        if (thing) // a lamp goes on changing as it did, also through a new key
            line.props().key(id, time).ifPresent(now -> {
                now.power().ifPresent(p -> key.addProperty("power", Math.round(p * 100) / 100.0));
                now.color().ifPresent(c -> key.addProperty("color", String.format("#%06x", c)));
            });
        SceneKeys.put(scene, track, key);
        return key;
    }
}
