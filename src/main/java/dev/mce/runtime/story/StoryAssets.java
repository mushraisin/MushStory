package dev.mce.runtime.story;

import dev.mce.runtime.net.AssetPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serves story images (D17). An id like {@code demo:mce/skins/lyra.png} is the file
 * {@code data/demo/mce/skins/lyra.png} in the world workspace or in a datapack. Only PNGs and 3D models
 * under {@code mce/} are served, so a client cannot read other data files.
 */
public final class StoryAssets {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Assets");

    public static final int LARGEST = 8 * 1024 * 1024;

    private StoryAssets() {}

    /** The file as it goes over the network. */
    public static AssetPayloads.Data packed(String id, byte[] file) {
        boolean json = id.endsWith(".json") && file.length > 0;
        return new AssetPayloads.Data(id, json ? ScenePayloads.gzip(new String(file, StandardCharsets.UTF_8)) : file);
    }

    public static void onAsk(ServerPlayer player, AssetPayloads.Ask ask) {
        ResourceLocation id = ResourceLocation.tryParse(ask.id());
        AssetPayloads.Data data = packed(
                ask.id(), id == null ? new byte[0] : read(player.server, id).orElse(new byte[0]));
        if (data.png().length > AssetPayloads.MAX_SENT) {
            LOGGER.warn("{} is larger than {} bytes, not sent", id, AssetPayloads.MAX_SENT);
            data = new AssetPayloads.Data(ask.id(), new byte[0]);
        }
        MceNetwork.send(player, data);
    }

    static boolean allowed(ResourceLocation id) {
        String path = id.getPath();
        boolean model = path.startsWith(GeoFiles.DIR) && (path.endsWith(GeoFiles.GEO) || path.endsWith(GeoFiles.MOVES));
        if (StorySounds.is(path)) return true;
        return path.startsWith("mce/") && (model || path.endsWith(".png")) && !path.contains("..");
    }

    public static Optional<byte[]> read(MinecraftServer server, ResourceLocation id) {
        return allowed(id) ? find(server, id) : Optional.empty();
    }

    /** Any file of a story, for the server itself. */
    static Optional<byte[]> find(MinecraftServer server, ResourceLocation id) {
        try {
            Path root = StoryManager.workspaceRoot(server);
            if (Files.isDirectory(root)) {
                try (Stream<Path> projects = Files.list(root)) {
                    for (Path project : projects.toList()) {
                        Path file = project.resolve("data")
                                .resolve(id.getNamespace())
                                .resolve(id.getPath());
                        if (Files.isRegularFile(file) && Files.size(file) <= LARGEST) {
                            return Optional.of(Files.readAllBytes(file));
                        }
                    }
                }
            }
            var res = server.getResourceManager().getResource(id);
            if (res.isPresent()) {
                try (InputStream in = res.get().open()) {
                    byte[] bytes = in.readNBytes(LARGEST + 1);
                    if (bytes.length <= LARGEST) return Optional.of(bytes);
                    LOGGER.warn("{} is larger than {} bytes, not sent", id, LARGEST);
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Cannot read story image {}", id, e);
        }
        return Optional.empty();
    }
}
