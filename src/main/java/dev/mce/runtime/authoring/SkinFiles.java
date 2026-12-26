package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.runtime.net.AssetPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.story.StoryAssets;
import dev.mce.runtime.story.StoryManager;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/**
 * Skins the author brings into a story from the editor (D56). They become files of the world
 * workspace, {@code data/<story>/mce/skins/<name>.png}, so an exported story carries them along.
 */
public final class SkinFiles {
    static final String DIR = "mce/skins/";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,48}");
    private static final Pattern FILE =
            Pattern.compile("([a-z0-9_.-]+)/data/([a-z0-9_.-]+)/(mce/(?:skins|effects|pictures)/.+\\.png)");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private SkinFiles() {}

    /** Where the pictures of effects are (D61). */
    static final String PARTICLES = "mce/effects/";

    /** Those of comics (D108). */
    static final String PICTURES = "mce/pictures/";

    /** Takes {@code {story, name, png}} from the editor; the answer names the skin. With {@code effect} it is a picture of particles. */
    static JsonObject save(MinecraftServer server, JsonObject body) throws IOException {
        if (body.has("sound")) return SoundFiles.save(server, body);
        String story = body.get("story").getAsString();
        String name = body.get("name").getAsString();
        boolean comic = body.has("comic"), effect = body.has("effect") || comic;
        byte[] png = Base64.getDecoder().decode(body.get("png").getAsString());
        JsonObject out = new JsonObject();
        out.add("issues", new JsonArray());
        if (!ResourceLocation.isValidNamespace(story)
                || story.contains("..")
                || !NAME.matcher(name).matches()
                || !(effect ? isPicture(png, comic ? 512 : 256) : isSkin(png))) {
            out.addProperty("message", effect ? "mce.editor.effect.bad" : "mce.editor.skin.bad");
            return out;
        }
        ResourceLocation id = free(server, story, (comic ? PICTURES : effect ? PARTICLES : DIR) + name, png);
        Path file = AuthoringService.project(server, story)
                .resolve("data")
                .resolve(story)
                .resolve(id.getPath());
        Files.createDirectories(file.getParent());
        Files.write(file, png);
        AssetPayloads.Data data = new AssetPayloads.Data(id.toString(), png);
        server.getPlayerList().getPlayers().forEach(p -> MceNetwork.send(p, data));
        out.addProperty(
                "message", (effect ? "mce.editor.effect.added:" : "mce.editor.skin.added:") + file.getFileName());
        out.addProperty(effect ? "picture" : "skin", id.toString());
        return out;
    }

    /** Another picture of the same name stays as it is: somebody may be wearing it. */
    private static ResourceLocation free(MinecraftServer server, String story, String path, byte[] png) {
        for (int i = 1; ; i++) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(story, path + (i == 1 ? "" : "_" + i) + ".png");
            var old = StoryAssets.read(server, id);
            if (old.isEmpty() || Arrays.equals(old.get(), png)) return id;
        }
    }

    static boolean isPng(byte[] file) {
        return file.length >= 33 && Arrays.equals(PNG, Arrays.copyOf(file, PNG.length));
    }

    /** A PNG of the size of a skin: 64x64 or the same drawn finer. */
    static boolean isSkin(byte[] png) {
        if (png.length < 33 || png.length > AssetPayloads.MAX_BYTES) return false;
        if (!isPng(png)) return false;
        ByteBuffer b = ByteBuffer.wrap(png);
        return AssetPayloads.skinSize(b.getInt(16), b.getInt(20));
    }

    /** Any picture up to so many dots wide and high. */
    static boolean isPicture(byte[] png, int most) {
        if (png.length > AssetPayloads.MAX_BYTES || !isPng(png)) return false;
        ByteBuffer b = ByteBuffer.wrap(png);
        return Math.min(b.getInt(16), b.getInt(20)) > 0 && Math.max(b.getInt(16), b.getInt(20)) <= most;
    }

    /** All skins of all stories, for the lists of the editor. */
    static JsonArray list(MinecraftServer server, String dir) {
        TreeSet<String> ids = new TreeSet<>();
        server.getResourceManager()
                .listResources(
                        dir.substring(0, dir.length() - 1), rl -> rl.getPath().endsWith(".png"))
                .keySet()
                .forEach(id -> ids.add(id.toString()));
        Path root = StoryManager.workspaceRoot(server);
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                files.map(f -> FILE.matcher(root.relativize(f).toString().replace('\\', '/')))
                        .filter(m -> m.matches() && m.group(3).startsWith(dir))
                        .forEach(m -> ids.add(m.group(2) + ":" + m.group(3)));
            } catch (IOException | java.io.UncheckedIOException e) {
                // the list is only a help; the skins of the packs are still in it
            }
        }
        JsonArray out = new JsonArray();
        ids.forEach(id -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            out.add(o);
        });
        return out;
    }
}
