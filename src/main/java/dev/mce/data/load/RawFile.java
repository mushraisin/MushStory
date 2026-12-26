package dev.mce.data.load;

import com.google.gson.JsonElement;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A story file read from some source but not yet decoded.
 *
 * @param origin where it came from; later origins override earlier ones for the same id
 * @param source human-readable location for messages (pack name + path)
 * @param json parsed JSON, empty if {@code parseError} is set
 */
public record RawFile(
        ResourceLocation id,
        FileKind kind,
        Origin origin,
        String source,
        Optional<JsonElement> json,
        Optional<String> parseError) {

    public enum Origin {
        DATAPACK,
        WORKSPACE
    }

    public String display() {
        return kind.label + " " + id;
    }
}
