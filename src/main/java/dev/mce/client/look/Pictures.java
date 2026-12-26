package dev.mce.client.look;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The pictures of the look and of the main menu by their file names. Render thread only. */
public final class Pictures {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Look");

    /** A picture that can be drawn. */
    public record Picture(ResourceLocation id, int width, int height) {}

    private static final int SMALL = 256;

    private final LookFiles files;
    private final Map<String, Optional<Picture>> known = new HashMap<>();
    private int count;

    public Pictures(LookFiles files) {
        this.files = files;
    }

    /** Large ones are smooth, small ones keep their pixels. */
    public Optional<Picture> get(String name) {
        return known.computeIfAbsent(name, n -> load(n, false));
    }

    /** One that always keeps its pixels. */
    public Optional<Picture> pixels(String name) {
        return known.computeIfAbsent(name, n -> load(n, true));
    }

    private Optional<Picture> load(String name, boolean pixels) {
        byte[] b = files.read(name);
        if (b == null) return Optional.empty();
        try {
            Raster.Pixels p = Raster.decode(b, b.length);
            Raster r = new Raster();
            r.upload(p, !pixels && Math.max(p.width(), p.height()) > SMALL);
            p.free();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mce", "dynamic/look/" + count++);
            Minecraft.getInstance().getTextureManager().register(id, r);
            return Optional.of(new Picture(id, r.width(), r.height()));
        } catch (IOException e) {
            LOGGER.warn("{}: {}", name, e.toString());
            return Optional.empty();
        }
    }

    /** They are read again when they are needed. */
    public void forget() {
        var textures = Minecraft.getInstance().getTextureManager();
        known.values().forEach(p -> p.ifPresent(x -> textures.release(x.id())));
        known.clear();
    }
}
