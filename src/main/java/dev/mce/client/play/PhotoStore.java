package dev.mce.client.play;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Pictures the player has taken: small ones, kept in the folder of the game for each world. */
final class PhotoStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Photo");
    static final int WIDE = 384, TALL = 256;

    private final Map<String, ResourceLocation> all = new HashMap<>();

    /** The texture of the picture with this name, or null when there is none. */
    ResourceLocation of(String id) {
        if (all.containsKey(id)) return all.get(id);
        ResourceLocation found = null;
        Path file = file(id);
        if (Files.isRegularFile(file))
            try (InputStream in = Files.newInputStream(file)) {
                found = show(id, NativeImage.read(in));
            } catch (IOException e) {
                LOGGER.warn("Cannot read the picture {}", file, e);
            }
        all.put(id, found);
        return found;
    }

    private static Path file(String id) {
        Minecraft mc = Minecraft.getInstance();
        String world = mc.getSingleplayerServer() != null
                ? mc.getSingleplayerServer()
                        .getWorldPath(LevelResource.ROOT)
                        .normalize()
                        .getFileName()
                        .toString()
                : mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "world";
        return mc.gameDirectory
                .toPath()
                .resolve("mce_photos")
                .resolve(world.replaceAll("[^\\w.-]", "_").replace("..", "_"))
                .resolve(id + ".png");
    }

    private static ResourceLocation show(String id, NativeImage image) {
        ResourceLocation at = ResourceLocation.fromNamespaceAndPath("mce", "photo/" + id);
        DynamicTexture t = new DynamicTexture(image);
        Minecraft.getInstance().getTextureManager().register(at, t);
        t.setFilter(true, false);
        return at;
    }

    /** What is on the screen now, cut to the frame of the camera. */
    static NativeImage take() {
        try (NativeImage whole =
                Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            int h = (int) (whole.getHeight() * PhotoFinder.SHARE), w = Math.min(whole.getWidth(), h * WIDE / TALL);
            NativeImage out = new NativeImage(WIDE, TALL, false);
            whole.resizeSubRectTo((whole.getWidth() - w) / 2, (whole.getHeight() - h) / 2, w, h, out);
            return out;
        }
    }

    void keep(String id, NativeImage image) {
        Path file = file(id);
        NativeImage copy = new NativeImage(WIDE, TALL, false);
        copy.copyFrom(image);
        all.put(id, show(id, image));
        Util.ioPool().execute(() -> {
            try (copy) {
                Files.createDirectories(file.getParent());
                copy.writeToFile(file);
            } catch (IOException e) {
                LOGGER.warn("Cannot keep the picture {}", file, e);
            }
        });
    }

    void clear() {
        all.values().forEach(t -> {
            if (t != null) Minecraft.getInstance().getTextureManager().release(t);
        });
        all.clear();
    }
}
