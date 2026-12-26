package dev.mce.client.play;

import dev.mce.client.look.SceneSet;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/** The scene of blocks that is seen now, for the author who arranges it (D209). */
public final class SceneHands {
    private static BlockScene now;

    private SceneHands() {}

    static void here(BlockScene scene) {
        now = scene;
    }

    static void gone(BlockScene scene) {
        if (now == scene) now = null;
    }

    /** Its name, or null when there is none. */
    public static String scene() {
        return now != null && now.on() && now.seen() > 0.9f ? now.name() : null;
    }

    /** What can be moved, and where on the screen it is. */
    public static Map<String, float[]> spots() {
        Map<String, float[]> all = new LinkedHashMap<>();
        if (scene() != null) now.handles().forEach((k, v) -> all.put(k, now.spot(v)));
        return all;
    }

    /** @param x, y so far on the screen, as large as the thing seems there; @param near blocks towards the camera */
    public static void move(String what, double x, double y, double near) {
        if (scene() == null) return;
        Vec3 at = now.handles().get(what);
        double dots = Math.max(1, now.dots(at == null ? now.to().z : at.z));
        SceneSet.move(now.name(), what, new Vec3(x / dots, -y / dots, near));
    }

    /** The camera goes that far and keeps looking the same way. */
    public static void walk(double x, double y) {
        if (scene() == null) return;
        double dots = Math.max(1, now.dots(now.to().z));
        Vec3 by = new Vec3(-x / dots, y / dots, 0);
        SceneSet.move(now.name(), "eye", by);
        SceneSet.move(now.name(), "aim", by);
    }

    /** The camera stays and looks elsewhere. */
    public static void turn(double x, double y) {
        if (scene() == null) return;
        double dots = Math.max(1, now.dots(now.to().z));
        SceneSet.move(now.name(), "aim", new Vec3(-x / dots, y / dots, 0));
    }

    public static void nearer(double by) {
        if (scene() == null) return;
        Vec3 way = now.to().subtract(now.from());
        if (by > 0 && way.length() < 1.6) return;
        SceneSet.move(now.name(), "eye", way.normalize().scale(by));
    }
}
