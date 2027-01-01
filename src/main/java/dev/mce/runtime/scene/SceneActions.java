package dev.mce.runtime.scene;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.ScenePlaces;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Actions of a scene (D77): a place without an anchor is counted from the scene, like all else in it. It
 * gets the scene as an anchor that is written out, so it stays right for what happens long after the scene.
 */
final class SceneActions {
    private static final Codec<List<Action>> LIST = Action.CODEC.listOf();
    private static final String MARK = "#";

    private SceneActions() {}

    /** What of a key stays in the story when it is passed over. */
    static boolean counts(TrackKey k) {
        return k instanceof TrackKey.SetVar
                || k instanceof TrackKey.World
                || k instanceof TrackKey.Checkpoint
                || k instanceof TrackKey.Do;
    }

    /** The keys a scene begins with; of what was before {@code from} only what still counts there. */
    static List<SceneTimeline.Fired> begin(SceneInstance s, int from) {
        List<SceneTimeline.Fired> all = new java.util.ArrayList<>(s.clock.begin(from));
        if (s.goesOn) all.removeIf(f -> f.key().t() < from && f.key() instanceof TrackKey.Do);
        all.removeIf(f -> f.key().t() < from && !counts(f.key()) && !(f.key() instanceof TrackKey.Anim a && a.loop()));
        return all;
    }

    /** Where the anchors are that a scene names. */
    static Map<String, V3> places(SceneDef def, AnchorFrame frame, ServerLevel level, BiConsumer<String, String> warn) {
        return ScenePlaces.of(def, frame, name -> {
            Optional<AnchorFrame> found = AnchorStore.get(level.getServer())
                    .find(name)
                    .filter(a -> a.dimension() == level.dimension())
                    .map(AnchorStore.Anchor::frame);
            if (found.isEmpty()) warn.accept("anchor_missing", "a scene points at anchor '" + name + "', not set here");
            return found;
        });
    }

    static List<Action> here(List<Action> actions, SceneInstance s) {
        JsonElement all = LIST.encodeStart(JsonOps.INSTANCE, actions).result().orElse(null);
        if (all == null || !all.toString().matches("(?s).*\"(pos|path)\".*")) return actions;
        AnchorFrame f = s.frame;
        tie(all, place(f.x(), f.y(), f.z(), f.yaw(), s.level));
        return LIST.parse(JsonOps.INSTANCE, all).result().orElse(actions);
    }

    /** A place written out, wherever the name of an anchor may stand. */
    static String place(double x, double y, double z, float yaw, ServerLevel in) {
        return MARK + x + "," + y + "," + z + "," + yaw + "," + in.dimension().location();
    }

    static void tie(JsonElement e, String here) {
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> tie(x, here));
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        o.entrySet().forEach(x -> tie(x.getValue(), here));
        if ((o.has("pos") || o.has("path")) && !o.has("anchor")) o.addProperty("anchor", here);
    }

    /** The place of an anchor that is written out, or nothing for a name. */
    static Optional<AnchorStore.Anchor> read(String anchor) {
        if (!anchor.startsWith(MARK)) return Optional.empty();
        String[] p = anchor.substring(MARK.length()).split(",");
        ResourceLocation level = ResourceLocation.tryParse(p[4]);
        return Optional.of(new AnchorStore.Anchor(
                ResourceKey.create(Registries.DIMENSION, level),
                Double.parseDouble(p[0]),
                Double.parseDouble(p[1]),
                Double.parseDouble(p[2]),
                Float.parseFloat(p[3])));
    }
}
