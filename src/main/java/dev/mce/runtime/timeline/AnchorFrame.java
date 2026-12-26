package dev.mce.runtime.timeline;

import dev.mce.data.model.V3;
import net.minecraft.world.level.block.Rotation;

/**
 * Scene space (D1): origin at the anchor, local X forward, Y up, Z right, turned by the anchor
 * yaw (Minecraft yaw: 0 = south, growing clockwise). Pure math, used on both sides.
 */
public record AnchorFrame(double x, double y, double z, float yaw) {
    public V3 toWorld(V3 local) {
        double a = Math.toRadians(yaw);
        double fx = -Math.sin(a), fz = Math.cos(a);
        double rx = -Math.cos(a), rz = -Math.sin(a);
        return new V3(x + fx * local.x() + rx * local.z(), y + local.y(), z + fz * local.x() + rz * local.z());
    }

    public V3 toLocal(V3 world) {
        double a = Math.toRadians(yaw);
        double dx = world.x() - x, dy = world.y() - y, dz = world.z() - z;
        double fx = -Math.sin(a), fz = Math.cos(a);
        double rx = -Math.cos(a), rz = -Math.sin(a);
        return new V3(dx * fx + dz * fz, dy, dx * rx + dz * rz);
    }

    public float toWorldYaw(float localYaw) {
        return yaw + localYaw;
    }

    /** How blocks with a front are turned: what looks along the way of the place still does. */
    public Rotation turn() {
        return Rotation.values()[Math.floorMod(Math.round((yaw + 90) / 90), 4)];
    }
}
