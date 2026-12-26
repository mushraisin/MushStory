package dev.mce.client.play;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * How the player stands beside the glass moth.
 *
 * @param feet from the middle of the place
 * @param yaw of the body, {@code look} of the head, {@code down} it looks
 */
record GrowStand(Vec3 feet, float large, float yaw, float look, float down, ResourceLocation pose) {
    static final Map<String, GrowStand> ALL = Map.of(
            "away", new GrowStand(new Vec3(-1.42, -0.96, 0.74), 1.67f, 156, 124, 14, pose("moth_perch")),
            "facing", new GrowStand(new Vec3(-1.21, -0.88, 0.40), 1.67f, -130, -100, 4, pose("moth_facing")));

    private static ResourceLocation pose(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    static GrowStand of(String name) {
        return ALL.getOrDefault(name, ALL.get("facing"));
    }
}
