package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/**
 * Ready skies of a scene (D186), so an author begins with a picture and not with numbers. Every colour can
 * be changed in the key.
 *
 * @see TrackKey.Sky
 */
public enum SkyLook {
    /** The sky the world has now. */
    USUAL("usual", 0, 0, 0, 0, 0xFFFFFF, 0, 0),
    ASH("ash", 0xB3C4D1, 0x73899C, 0x2B3D50, 0x9FB4C4, 0x93AABD, 0x5E7082, 0),
    DUSK("dusk", 0xFFC49A, 0x8F6A92, 0x1A1C3C, 0xFFB47C, 0xE0B0A8, 0x6B4A72, 0.4),
    BLOOD("blood", 0xEE9A68, 0xA83A26, 0x3C0E0C, 0xFFB070, 0xF09070, 0x501A16, 0),
    NIGHT("midnight", 0x4A5F86, 0x1C2748, 0x060818, 0x6F8FC8, 0x6078A8, 0x18203A, 1),
    STORM("storm", 0x7C8478, 0x414B47, 0x161B1D, 0xA8B08C, 0x8A968E, 0x2A3130, 0),
    DAWN("dawn", 0xFFDDA8, 0x9AC0E4, 0x3A69B0, 0xFFF0C0, 0xFFF0DC, 0xFFFFFF, 0),
    EMPTY("empty", 0x0A0A12, 0x05050A, 0x000003, 0x181A28, 0x8088A0, 0x101018, 1);

    public final String id;
    /** At the horizon, above it, over the head; around the bright place; of the light on the land; of the clouds. */
    public final int low, middle, high, glow, light, cloud;

    public final double stars;

    SkyLook(String id, int low, int middle, int high, int glow, int light, int cloud, double stars) {
        this.id = id;
        this.low = low;
        this.middle = middle;
        this.high = high;
        this.glow = glow;
        this.light = light;
        this.cloud = cloud;
        this.stars = stars;
    }

    public static final Codec<SkyLook> CODEC = Primitives.enumOf(values(), o -> o.id);
}
