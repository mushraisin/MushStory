package dev.mce.data.model;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.mce.data.codec.ErrorPaths;

/** Segment easing: linear|step|easeIn|easeOut|easeInOut|smooth|custom:<curve name in project.json>. */
public record Easing(Kind kind, String curve) {
    public static final Easing LINEAR = new Easing(Kind.LINEAR, "");
    public static final Easing EASE_IN_OUT = new Easing(Kind.EASE_IN_OUT, "");

    public enum Kind {
        LINEAR("linear"),
        STEP("step"),
        EASE_IN("easeIn"),
        EASE_OUT("easeOut"),
        EASE_IN_OUT("easeInOut"),
        /** Goes through the keys of an animation without stopping at each. */
        SMOOTH("smooth"),
        CUSTOM("custom");

        final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    public static final Codec<Easing> CODEC = Codec.STRING.comapFlatMap(Easing::parse, Easing::toId);

    private static DataResult<Easing> parse(String s) {
        if (s.startsWith("custom:") && s.length() > 7)
            return DataResult.success(new Easing(Kind.CUSTOM, s.substring(7)));
        for (Kind k : Kind.values()) {
            if (k != Kind.CUSTOM && k.id.equals(s)) return DataResult.success(new Easing(k, ""));
        }
        return DataResult.error(() -> ErrorPaths.line(
                "", "unknown easing '" + s + "', expected linear|step|easeIn|easeOut|easeInOut|smooth|custom:<id>"));
    }

    private String toId() {
        return kind == Kind.CUSTOM ? "custom:" + curve : kind.id;
    }
}
