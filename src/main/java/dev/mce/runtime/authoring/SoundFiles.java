package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.runtime.story.StoryAssets;
import dev.mce.runtime.story.StorySounds;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/** Sounds the author brings into a story from the editor (D64). */
final class SoundFiles {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,48}");

    private SoundFiles() {}

    /** Takes {@code {story, name, sound}}; the answer names the sound. */
    static JsonObject save(MinecraftServer server, JsonObject body) throws IOException {
        String story = body.get("story").getAsString(), name = body.get("name").getAsString();
        byte[] file = Base64.getDecoder().decode(body.get("sound").getAsString());
        String end = ending(file);
        JsonObject out = new JsonObject();
        out.add("issues", new JsonArray());
        if (end == null
                || file.length > StoryAssets.LARGEST
                || !ResourceLocation.isValidNamespace(story)
                || story.contains("..")
                || !NAME.matcher(name).matches()) {
            out.addProperty("message", "mce.editor.sound.bad");
            return out;
        }
        ResourceLocation id = free(server, story, name, end, file);
        Path to = AuthoringService.project(server, story)
                .resolve("data")
                .resolve(story)
                .resolve(id.getPath());
        Files.createDirectories(to.getParent());
        Files.write(to, file);
        StorySounds.tell(server, server.getPlayerList().getPlayers());
        out.addProperty("message", "mce.editor.sound.added:" + to.getFileName());
        out.addProperty("sound", id.toString());
        return out;
    }

    /** Another sound of the same name stays as it is: something may play it. */
    private static ResourceLocation free(MinecraftServer server, String story, String name, String end, byte[] file) {
        for (int i = 1; ; i++) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                    story, StorySounds.DIR + name + (i == 1 ? "" : "_" + i) + end);
            var old = StoryAssets.read(server, id);
            if (old.isEmpty() || Arrays.equals(old.get(), file)) return id;
        }
    }

    /** What the first bytes say the file is, or null. */
    static String ending(byte[] file) {
        if (file.length < 44) return null;
        String head = new String(file, 0, 4, StandardCharsets.US_ASCII);
        return head.equals("OggS") ? ".ogg" : head.equals("RIFF") ? ".wav" : null;
    }

    static JsonArray list(MinecraftServer server) {
        JsonArray out = new JsonArray();
        StorySounds.all(server).forEach(id -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            out.add(o);
        });
        return out;
    }
}
