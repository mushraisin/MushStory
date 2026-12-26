package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.AnimsEvent;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Touch;
import dev.mce.runtime.npc.Leans;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** Puts somebody of a scene right at the block that a movement leans on (D164). */
final class LeanKeys {
    private static final double REACH = 3;

    private LeanKeys() {}

    /** What the movement of a key touches. */
    static Optional<Touch> touch(JsonObject key) {
        ResourceLocation id = key.has("anim") ? ResourceLocation.tryParse(key.get("anim").getAsString()) : null;
        var anims = id == null ? null : NeoForge.EVENT_BUS.post(new AnimsEvent()).anims();
        var def = anims == null ? null : anims.def(id);
        return def == null ? Optional.empty() : Touch.of(def);
    }

    /** Moves whoever the key is about; returns what is to be said. */
    static String put(DocTree tree, JsonObject key, AnchorFrame frame, Runnable changed) {
        String who = who(tree.doc, key);
        var level = Minecraft.getInstance().level;
        Touch touch = touch(key).orElse(null);
        if (who == null || level == null || touch == null) return "";
        int time = SceneKeys.number(key, "t"), track = track(tree.doc, who);
        JsonObject now = track < 0 ? null : at(SceneKeys.keys(tree.doc, track), time);
        V3 local = now != null && now.has("pos") ? vec(now.getAsJsonArray("pos")) : spawn(tree.doc, who);
        float yaw = now != null && now.has("rot") ? now.getAsJsonArray("rot").get(1).getAsFloat() : 0;
        V3 w = frame.toWorld(local);
        Uses.Spot spot = Leans.near(level, new Vec3(w.x(), w.y(), w.z()), frame.toWorldYaw(yaw), touch, REACH)
                .orElse(null);
        if (spot == null) return "! " + I18n.get("mce.editor.lean.none");
        tree.history.remember(tree);
        if (now == null) {
            JsonObject t = new JsonObject();
            t.addProperty("type", "actor");
            t.addProperty("target", who);
            SceneKeys.tracks(tree.doc).add(t);
            now = new JsonObject();
            now.addProperty("t", time);
            SceneKeys.put(tree.doc, SceneKeys.tracks(tree.doc).size() - 1, now);
            track = track(tree.doc, who);
        }
        V3 to = frame.toLocal(new V3(spot.pos().x, spot.pos().y, spot.pos().z));
        String was = String.valueOf(now.get("pos"));
        for (var e : SceneKeys.keys(tree.doc, track)) { // whoever stays there stays at the block
            JsonObject k = e.getAsJsonObject();
            if (k != now && !String.valueOf(k.get("pos")).equals(was)) continue;
            k.add("pos", SceneKeys.vec(to.x(), to.y(), to.z()));
            k.add("rot", SceneKeys.vec(0, Mth.wrapDegrees(spot.yaw() - frame.yaw()), 0));
        }
        changed.run();
        return I18n.get("mce.editor.lean.done");
    }

    private static String who(JsonObject scene, JsonObject key) {
        for (var t : SceneKeys.tracks(scene)) {
            JsonObject o = t.getAsJsonObject();
            if (!o.has("keys") || !o.has("target")) continue;
            for (var k : o.getAsJsonArray("keys")) if (k == key) return o.get("target").getAsString();
        }
        return null;
    }

    private static int track(JsonObject scene, String who) {
        for (int i = 0; i < SceneKeys.tracks(scene).size(); i++) {
            JsonObject t = SceneKeys.track(scene, i);
            if (t.get("type").getAsString().equals("actor")
                    && t.has("target")
                    && t.get("target").getAsString().equals(who)) return i;
        }
        return -1;
    }

    /** The last key by then, or the first of all. */
    private static JsonObject at(JsonArray keys, int time) {
        JsonObject best = null;
        for (var e : keys) {
            JsonObject k = e.getAsJsonObject();
            if (best == null || SceneKeys.number(k, "t") <= time) best = k;
        }
        return best;
    }

    private static V3 spawn(JsonObject scene, String who) {
        if (scene.has("actors"))
            for (var a : scene.getAsJsonArray("actors")) {
                JsonObject o = a.getAsJsonObject();
                if (o.get("id").getAsString().equals(who) && o.has("spawn")) return vec(o.getAsJsonArray("spawn"));
            }
        return V3.ZERO;
    }

    private static V3 vec(JsonArray a) {
        return new V3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }
}
