package dev.mce.runtime.timeline;

import dev.mce.data.model.Enums;
import dev.mce.data.model.V3;

/**
 * A camera transform in scene (anchor-local) space. Angles in degrees: pitch (down positive,
 * like Minecraft), yaw relative to the anchor forward, roll.
 */
public record Pose(V3 pos, float pitch, float yaw, float roll, double fov, Enums.Perspective perspective) {}
