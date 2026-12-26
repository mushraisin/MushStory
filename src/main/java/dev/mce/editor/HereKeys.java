package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Keys made from where the author stands and looks (D21, D35). */
final class HereKeys {
    private static final double FAR = 24, NEAR = 6;

    private HereKeys() {}

    /** Where a new thing goes: in the middle of the picture, not far away, on the ground if there is any. */
    static V3 ahead(Minecraft mc) {
        var c = mc.gameRenderer.getMainCamera();
        Vec3 eye = c.getPosition(), look = new Vec3(c.getLookVector()), at = clip(mc, eye, eye.add(look.scale(NEAR)));
        if (at == null) {
            Vec3 far = eye.add(look.scale(NEAR));
            at = clip(mc, far, far.subtract(0, FAR, 0));
            if (at == null) at = far;
        }
        return new V3(at.x, at.y, at.z);
    }

    private static Vec3 clip(Minecraft mc, Vec3 from, Vec3 to) {
        var hit =
                mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return null;
        boolean wall = hit.getDirection().getAxis().isHorizontal(); // in front of a wall, not half inside it
        Vec3 off = Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(wall ? 0.6 : 0);
        return hit.getLocation().add(off);
    }

    /** Adds a thing with a track of its own; returns the track and the key. */
    static int[] add(JsonObject scene, JsonObject prop, int t, V3 at) {
        if (!scene.has("props")) scene.add("props", new JsonArray());
        JsonArray props = scene.getAsJsonArray("props");
        JsonElement first = prop.entrySet().iterator().next().getValue();
        String what = first.isJsonPrimitive() ? first.getAsString() : "light";
        String name = what.replaceAll("\\[.*", "").replaceAll(".*[:/]", "").replaceAll("[^a-z0-9_]", "_"), id = name;
        for (int n = 2; taken(scene, id); n++) id = name + "_" + n;
        JsonObject made = new JsonObject();
        made.addProperty("id", id);
        prop.entrySet().forEach(e -> made.add(e.getKey(), e.getValue()));
        props.add(made);
        JsonObject track = new JsonObject();
        track.addProperty("type", "prop");
        track.addProperty("target", id);
        track.add("keys", new JsonArray());
        SceneKeys.tracks(scene).add(track);
        double
                up =
                        prop.has("item")
                                ? 0.3
                                : prop.has("light")
                                        ? prop.getAsJsonObject("light").has("cone") ? 3.5 : 1.5
                                        : 0,
                right = 0; // an item is placed by its middle
        // beside the ones added before: right, left, farther right...
        while (crowded(scene, at.x(), at.z() + right)) right = right > 0 ? -right : 1.2 - right;
        int n = SceneKeys.tracks(scene).size() - 1;
        int key = put(scene, n, t, new V3(at.x(), at.y() + up, at.z() + right));
        // a beam from above shows at once what it is
        if (prop.has("light") && prop.getAsJsonObject("light").has("cone"))
            SceneKeys.keys(scene, n).get(key).getAsJsonObject().add("rot", SceneKeys.vec(60, 0, 0));
        return new int[] {n, key};
    }

    /** What was in the hand lies in the scene now, so the hand is empty there. */
    static void emptyHand(JsonObject scene, JsonObject prop, LocalPlayer p) {
        String held = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(p.getMainHandItem().getItem())
                .toString();
        if (!prop.has("item") || !prop.get("item").getAsString().equals(held)) return;
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++)
            for (var k : SceneKeys.keys(scene, t))
                if (k.getAsJsonObject().has("action")
                        && k.getAsJsonObject().get("action").getAsString().equals("hold")) return;
        JsonObject key = new JsonObject();
        key.addProperty("action", "hold");
        key.addProperty("actor", "player");
        key.addProperty("item", "minecraft:air");
        SceneOffers.whole(scene, key, 0);
    }

    private static boolean crowded(JsonObject scene, double x, double z) {
        for (int t = 0; t < SceneKeys.tracks(scene).size(); t++) {
            if (!thing(scene, t)) continue;
            for (var e : SceneKeys.keys(scene, t)) {
                JsonObject k = e.getAsJsonObject();
                if (k.has("on") || k.has("block") || !k.has("pos")) continue;
                JsonArray p = k.getAsJsonArray("pos");
                if (Math.hypot(p.get(0).getAsDouble() - x, p.get(2).getAsDouble() - z) < 0.9) return true;
            }
        }
        return false;
    }

    private static boolean taken(JsonObject scene, String id) {
        if (id.equals("player")) return true;
        for (String list : new String[] {"props", "actors"}) {
            if (!scene.has(list)) continue;
            for (var e : scene.getAsJsonArray(list))
                if (e.getAsJsonObject().get("id").getAsString().equals(id)) return true;
        }
        return false;
    }

    static boolean thing(JsonObject scene, int track) {
        return track >= 0
                && track < SceneKeys.tracks(scene).size()
                && "prop".equals(SceneKeys.track(scene, track).get("type").getAsString());
    }

    static void name(UiButton button, JsonObject scene, int track) {
        boolean thing = thing(scene, track);
        button.setMessage(Component.translatable("mce.editor.time." + (thing ? "prop_here" : "camera_here")));
        button.icon(thing ? Icon.THING : Icon.CAMERA);
    }

    /** With a track of a thing picked: the thing goes where the author looks. Otherwise a shot from here. */
    static int[] put(JsonObject scene, int track, int t, AnchorFrame frame, LocalPlayer p) {
        if (!thing(scene, track)) {
            V3 eye = new V3(p.getX(), p.getEyeY(), p.getZ());
            return SceneKeys.putCamera(scene, SceneKeys.camera(t, frame, eye, p.getXRot(), p.getYRot()));
        }
        Vec3 at = p.pick(FAR, 1, false).getLocation();
        return new int[] {track, put(scene, track, t, frame.toLocal(new V3(at.x, at.y, at.z)))};
    }

    /** A key at the same moment is moved, and keeps how the thing is turned. */
    static int put(JsonObject scene, int track, int t, V3 at) {
        JsonObject key = new JsonObject();
        var keys = SceneKeys.keys(scene, track);
        for (int i = keys.size() - 1; i >= 0; i--) {
            JsonObject k = keys.get(i).getAsJsonObject();
            if (SceneKeys.number(k, "t") == t) key = keys.remove(i).getAsJsonObject();
            else if (SceneKeys.number(k, "t") < t && key.size() == 0) {
                for (String same : new String[] {"rot", "scale"})
                    if (k.has(same)) key.add(same, k.get(same).deepCopy());
                break;
            }
        }
        for (String tie : new String[] {"on", "at", "block", "hidden"}) key.remove(tie);
        key.addProperty("t", t);
        key.add("pos", SceneKeys.vec(at.x(), at.y(), at.z()));
        return SceneKeys.put(scene, track, key);
    }
}
