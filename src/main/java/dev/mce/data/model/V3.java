package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.IndexedListCodec;
import java.util.List;

/** Immutable 3-vector for positions ([x, y, z], anchor-local per D1) and rotations ([pitch, yaw, roll]). */
public record V3(double x, double y, double z) {
    public V3 add(V3 o) {
        return new V3(x + o.x, y + o.y, z + o.z);
    }

    public static final V3 ZERO = new V3(0, 0, 0);

    public static final Codec<V3> CODEC = IndexedListCodec.of(Codec.DOUBLE, 3, 3)
            .xmap(l -> new V3(l.get(0), l.get(1), l.get(2)), v -> List.of(v.x, v.y, v.z));
}
