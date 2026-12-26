package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.runtime.net.AssetPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.story.GeoFiles;
import dev.mce.runtime.story.StoryAssets;
import dev.mce.runtime.story.StoryManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/** 3D models the author brings into a story from the editor (D59), kept next to its skins. */
final class ModelFiles {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,48}");
    private static final Pattern FILE =
            Pattern.compile("([a-z0-9_.-]+)/data/([a-z0-9_.-]+)/(mce/models/.+\\.geo\\.json)");

    private ModelFiles() {}

    /**
     * Takes {@code {story, name, geo, moves, picture, over}}; the answer names the model. {@code over} is
     * the model the character has now: brought in again under the same name, it is replaced.
     */
    static JsonObject save(MinecraftServer server, JsonObject body) throws IOException {
        String story = body.get("story").getAsString(), name = body.get("name").getAsString();
        byte[] png = Base64.getDecoder().decode(body.get("picture").getAsString());
        JsonObject geo = body.getAsJsonObject("geo"), out = new JsonObject();
        out.add("issues", new JsonArray());
        boolean good = ResourceLocation.isValidNamespace(story)
                && !story.contains("..")
                && NAME.matcher(name).matches()
                && GeoFiles.isGeo(geo)
                && SkinFiles.isPng(png);
        Map<String, byte[]> files = new LinkedHashMap<>();
        if (good) {
            files.put(GeoFiles.MOVES, bytes(body.getAsJsonObject("moves")));
            files.put(".png", png);
            files.put(GeoFiles.GEO, bytes(geo)); // the last: with it the new model is seen
            for (byte[] f : files.values())
                good &= StoryAssets.packed(".json", f).png().length <= AssetPayloads.MAX_SENT;
        }
        if (!good) {
            out.addProperty("message", "mce.editor.model.bad");
            return out;
        }
        String over = body.has("over") ? body.get("over").getAsString() : "";
        ResourceLocation id = free(server, story, name, over);
        Path data = AuthoringService.project(server, story).resolve("data").resolve(story);
        for (var f : files.entrySet()) {
            ResourceLocation one = GeoFiles.beside(id, f.getKey());
            Path file = data.resolve(one.getPath());
            Files.createDirectories(file.getParent());
            Files.write(file, f.getValue());
            AssetPayloads.Data sent = StoryAssets.packed(one.toString(), f.getValue());
            server.getPlayerList().getPlayers().forEach(p -> MceNetwork.send(p, sent));
        }
        MceServices.get().npcs().forgetSizes();
        out.addProperty("message", "mce.editor.model.added:" + name);
        out.addProperty("model", id.toString());
        return out;
    }

    private static byte[] bytes(JsonObject o) {
        return o.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static ResourceLocation free(MinecraftServer server, String story, String name, String over) {
        for (int i = 1; ; i++) {
            String path = GeoFiles.DIR + name + (i == 1 ? "" : "_" + i) + GeoFiles.GEO;
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(story, path);
            if (id.toString().equals(over) || StoryAssets.read(server, id).isEmpty()) return id;
        }
    }

    /** Puts the models of all stories and what they can do into the lists of the editor. */
    static void list(MinecraftServer server, JsonObject out) {
        TreeSet<String> ids = new TreeSet<>();
        server.getResourceManager()
                .listResources("mce/models", rl -> rl.getPath().endsWith(GeoFiles.GEO))
                .keySet()
                .forEach(id -> ids.add(id.toString()));
        Path root = StoryManager.workspaceRoot(server);
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                files.map(f -> FILE.matcher(root.relativize(f).toString().replace('\\', '/')))
                        .filter(Matcher::matches)
                        .forEach(m -> ids.add(m.group(2) + ":" + m.group(3)));
            } catch (IOException | java.io.UncheckedIOException e) {
                // the list is only a help; the models of the packs are still in it
            }
        }
        JsonArray models = new JsonArray(), moves = new JsonArray();
        Map<String, String> whose = new LinkedHashMap<>(); // two models may both have a "nod"
        for (String id : ids) {
            ResourceLocation geo = ResourceLocation.parse(id);
            String name =
                    geo.getPath().substring(GeoFiles.DIR.length(), geo.getPath().length() - GeoFiles.GEO.length());
            models.add(named(id, name));
            StoryAssets.read(server, GeoFiles.beside(geo, GeoFiles.MOVES))
                    .flatMap(GeoFiles::json)
                    .ifPresent(f -> GeoFiles.moves(f)
                            .forEach(m -> whose.merge(
                                    geo.getNamespace() + ":" + m, "3D " + name, (a, b) -> a + ", " + name)));
        }
        whose.forEach((id, label) -> moves.add(named(id, label)));
        out.add("models", models);
        out.add("moves", moves);
    }

    private static JsonObject named(String id, String label) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("label", label);
        return o;
    }
}
