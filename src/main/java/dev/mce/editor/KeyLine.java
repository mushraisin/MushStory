package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;

/**
 * A line of the key panel: a field, there already or offered.
 *
 * @param of what it is a field of: the key, the light of a thing, or an action in it
 * @param path where that is in the document
 * @param depth how far it is moved to the right
 */
record KeyLine(String name, JsonElement value, boolean there, boolean extra, JsonObject of, String path, int depth) {
    /** The time scale, the line below it and the picture take care of these. */
    private static final Set<String> ELSEWHERE =
            Set.of("schemaVersion", "t", "action", "text", "keys", "then", "else", "do");

    /** Words of the story: the value is their key. */
    boolean words() {
        return DocTree.isTextKey(value);
    }

    /** Counted in ticks, shown in seconds. */
    static final Set<String> TICKS =
            Set.of("duration", "ticks", "in", "out", "hold", "blend", "fadeIn", "fadeOut", "from");

    static boolean shown(String name, JsonElement v) {
        return !ELSEWHERE.contains(name) && (v.isJsonPrimitive() || DocTree.numbers(v));
    }

    boolean number() {
        return value.isJsonArray() || value.getAsJsonPrimitive().isNumber();
    }

    boolean flag() {
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean();
    }

    /** One of its numbers; {@code axis} is -1 for the whole value. */
    double number(int axis) {
        return axis < 0 ? value.getAsDouble() : value.getAsJsonArray().get(axis).getAsDouble();
    }

    /** Written without a dot, like a count of presses. */
    boolean whole() {
        return value.isJsonPrimitive()
                && value.getAsString().matches("-?\\d+")
                && !name.matches("speed|scale|power|volume|pitch|range|cone|edge|haze|flicker");
    }
}
