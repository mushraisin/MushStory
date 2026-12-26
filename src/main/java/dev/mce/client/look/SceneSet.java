package dev.mce.client.look;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Optional;
import net.minecraft.world.phys.Vec3;

/**
 * How an author has arranged the scenes of the mechanics (D209), {@code scenes.json} of the look: for each scene how far its
 * camera and the things in it are moved, and a picture instead of its blocks.
 */
public final class SceneSet {
    public static final String FILE = "scenes.json";
    private static JsonObject doc = new JsonObject();
    private static Looks looks;

    private SceneSet() {}

    static void load(Looks from) {
        looks = from;
        doc = from.files.json(FILE);
    }

    private static JsonObject of(String scene) {
        return doc.get(scene) instanceof JsonObject o ? o : new JsonObject();
    }

    /** How far something is moved, in blocks. */
    public static Vec3 moved(String scene, String what) {
        if (!(of(scene).get(what) instanceof JsonArray a) || a.size() != 3) return Vec3.ZERO;
        try {
            return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
        } catch (RuntimeException e) {
            return Vec3.ZERO;
        }
    }

    public static Optional<Pictures.Picture> picture(String scene) {
        String file = of(scene).has("picture") ? of(scene).get("picture").getAsString() : "";
        return file.isBlank() || looks == null ? Optional.empty() : looks.pictures.get(file);
    }

    public static boolean own(String scene) {
        return doc.has(scene);
    }

    // --- by the author ---

    public static void move(String scene, String what, Vec3 by) {
        Vec3 to = moved(scene, what).add(by);
        JsonArray a = new JsonArray();
        for (double d : new double[] {to.x, to.y, to.z}) a.add(Math.round(Math.clamp(d, -12, 12) * 1000) / 1000.0);
        put(scene).add(what, a);
    }

    /** An empty name takes the picture away. */
    public static void picture(String scene, String file) {
        if (file.isBlank()) put(scene).remove("picture");
        else put(scene).addProperty("picture", file);
        if (looks != null) looks.pictures.forget();
    }

    public static void usual(String scene) {
        doc.remove(scene);
    }

    public static void save() throws IOException {
        if (looks != null) looks.files.write(FILE, doc);
    }

    private static JsonObject put(String scene) {
        if (!(doc.get(scene) instanceof JsonObject)) doc.add(scene, new JsonObject());
        return doc.getAsJsonObject(scene);
    }
}
