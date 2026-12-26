package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Feature;
import dev.mce.data.model.FaceDef.Box;
import org.joml.Vector3f;

/**
 * Where an animation puts a part of a face (D58): made bigger or smaller and turned around its middle,
 * then moved. Coordinates are pixels of the 8x8 face as it is seen, y down.
 */
public record FacePlace(float cx, float cy, float dx, float dy, float turn, float wide, float tall) {
    public static final FacePlace SAME = new FacePlace(0, 0, 0, 0, 0, 1, 1);
    /** How far a part may go and how big it may be. */
    public static final float FAR = 8, BIG = 4;

    public static FacePlace of(BodyPose pose, Feature part, Box box) {
        Vector3f p = pose.facePos(part), s = pose.faceSize(part);
        if (p.lengthSquared() < 1e-6f && Math.abs(s.x - 1) < 1e-3f && Math.abs(s.y - 1) < 1e-3f) return SAME;
        return new FacePlace(
                box.x() + box.width() / 2,
                box.y() + box.height() / 2,
                -clamp(p.x, -FAR, FAR), // the character's right is our left
                -clamp(p.y, -FAR, FAR),
                (float) Math.toRadians(p.z),
                clamp(s.x, 0, BIG),
                clamp(s.y, 0, BIG));
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    public boolean same() {
        return this == SAME;
    }

    /** Where a point of the skin goes. */
    public float[] to(float x, float y) {
        if (same()) return new float[] {x, y};
        float px = (x - cx) * wide, py = (y - cy) * tall;
        float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        return new float[] {cx + dx + px * c - py * s, cy + dy + px * s + py * c};
    }

    /** A point of the picture as if the part was not turned, from its middle; sizes stay. */
    public float[] from(float x, float y) {
        float px = x - cx - dx, py = y - cy - dy;
        float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        return new float[] {px * c + py * s, py * c - px * s};
    }
}
