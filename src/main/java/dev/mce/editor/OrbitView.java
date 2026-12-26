package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.Optional;
import java.util.Set;

/** A view around one body while it is posed (D43): the scene itself keeps its camera. */
final class OrbitView {
    private static final double NEAR = 1.2, FAR = 12;
    /** The view turns around a point under the waist: the time scale covers the lower part of the screen. */
    private static final double LOW = 0.55, FACE = 1.5;

    /** Effects that would cover or shake the picture. */
    private static final Set<String> COVERS =
            Set.of("fade", "flash", "shake", "blur", "filter", "letterbox", "look", "control");

    private V3 middle = V3.ZERO;
    private double yaw, pitch, far, high = LOW;
    private double back; // how far it was before it came to the face

    /** Looks at a body from its front, a little from the side and above. */
    OrbitView front(V3 feet, float bodyYaw) {
        middle = up(feet);
        yaw = bodyYaw + 180 + 25;
        pitch = 10;
        far = 3.9;
        return this;
    }

    /** Goes on from where the scene looks from now. */
    OrbitView from(V3 feet, V3 eye) {
        middle = up(feet);
        float[] look = SceneTimeline.lookAt(eye, middle);
        double x = eye.x() - middle.x(), y = eye.y() - middle.y(), z = eye.z() - middle.z();
        pitch = clamp(look[0]);
        yaw = look[1];
        far = Math.max(NEAR, Math.min(FAR, Math.sqrt(x * x + y * y + z * z)));
        return this;
    }

    /** Comes to the face and goes back. */
    void face(boolean on, float bodyYaw) {
        if (on == (high == FACE)) return;
        high = on ? FACE : LOW;
        if (on) {
            back = far;
            far = NEAR;
            yaw = bodyYaw + 180 + 12;
            pitch = 0;
        } else far = back;
    }

    private V3 up(V3 feet) {
        return new V3(feet.x(), feet.y() + high, feet.z());
    }

    private static double clamp(double pitch) {
        return Math.max(-80, Math.min(80, pitch));
    }

    void follow(V3 feet) {
        middle = up(feet);
    }

    void turn(double dx, double dy) {
        yaw += dx;
        pitch = clamp(pitch + dy);
    }

    void nearer(double notches) {
        far = Math.max(NEAR, Math.min(FAR, far * Math.pow(0.88, notches)));
    }

    /** The scene with this view instead of its camera. */
    Optional<SceneDef> of(JsonObject scene) {
        JsonObject copy = scene.deepCopy();
        JsonArray tracks = new JsonArray();
        for (JsonElement e : SceneKeys.tracks(copy)) {
            JsonObject t = e.getAsJsonObject();
            String type = t.get("type").getAsString();
            if (type.equals("camera")) continue;
            if (type.equals("event") && t.has("keys")) {
                JsonArray keys = new JsonArray();
                for (JsonElement k : t.getAsJsonArray("keys")) {
                    JsonObject key = k.getAsJsonObject();
                    if (!key.has("action") || !COVERS.contains(key.get("action").getAsString())) keys.add(key);
                }
                t.add("keys", keys);
            }
            tracks.add(t);
        }
        double a = Math.toRadians(yaw), p = Math.toRadians(pitch), flat = Math.cos(p) * far;
        JsonObject key = new JsonObject(), camera = new JsonObject();
        key.addProperty("t", 0);
        key.add(
                "pos",
                SceneKeys.vec(
                        middle.x() - Math.cos(a) * flat,
                        Math.max(middle.y() - high + 0.1, middle.y() + Math.sin(p) * far), // not under the ground
                        middle.z() - Math.sin(a) * flat));
        key.add("rot", SceneKeys.vec(pitch, yaw, 0));
        key.addProperty("fov", 50);
        key.addProperty("perspective", "third");
        JsonArray keys = new JsonArray();
        keys.add(key);
        camera.addProperty("type", "camera");
        camera.add("keys", keys);
        tracks.add(camera);
        copy.add("tracks", tracks);
        return SceneDef.CODEC.parse(JsonOps.INSTANCE, copy).result();
    }
}
