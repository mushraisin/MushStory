package dev.mce.data.load;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Turns a reader into a {@link RawFile}, capturing syntax errors instead of throwing. */
final class JsonFiles {
    private JsonFiles() {}

    static RawFile read(ResourceLocation id, FileKind kind, RawFile.Origin origin, String source, Reader reader) {
        try (reader) {
            JsonElement json = JsonParser.parseReader(reader);
            return new RawFile(id, kind, origin, source, Optional.of(json), Optional.empty());
        } catch (JsonParseException | IOException e) {
            String msg = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
            return new RawFile(id, kind, origin, source, Optional.empty(), Optional.of("invalid JSON: " + msg));
        }
    }
}
