package dev.mce.client.sky;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.runtime.timeline.Heavens;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FastColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a land in the sky is made of (D186): a map of it and the pictures of its blocks. A story brings its own
 * with {@code assets/<story>/sky/<name>.json}, or just any map of a planet as a PNG: every dot of it becomes the
 * block of the nearest colour.
 */
public final class LandPicture {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Sky");
    private static final int DOT = 16, BLOCKS = 40;
    /** Kinds of ground a dot of a plain picture can become; the rest are houses, roads and fire. */
    private static final int KINDS = 13;
    /** Lists may end after the 32nd block: what stands then for a cactus, coloured layers, deep stone, ice and a sail. */
    private static final int[] LATER = {16, 8, 8, 8, 8, 9, 11, 10};

    private static final FileToIdConverter FILES = FileToIdConverter.json("sky");
    private static final Map<String, Optional<LandPicture>> ALL = new HashMap<>();

    /** Drawn as it is: nothing between two dots, smaller pictures for what is far. */
    private static final class Texture extends AbstractTexture {
        Texture(List<NativeImage> levels) {
            TextureUtil.prepareImage(
                    getId(),
                    levels.size() - 1,
                    levels.getFirst().getWidth(),
                    levels.getFirst().getHeight());
            for (int i = 0; i < levels.size(); i++) levels.get(i).upload(i, 0, 0, false);
            setFilter(false, levels.size() > 1);
            levels.forEach(NativeImage::close);
        }

        @Override
        public void load(ResourceManager from) {}
    }

    /** Worked out beside the game, so that nothing stops when a land comes into sight. */
    private static final class Squares {
        private final CompletableFuture<LandBlocks> way;
        private AbstractTexture done;

        Squares(CompletableFuture<LandBlocks> way) {
            this.way = way;
        }

        AbstractTexture get() {
            if (done != null) return done;
            LandBlocks b = way.join();
            NativeImage out = new NativeImage(b.wide(), b.tall(), false);
            for (int y = 0; y < b.tall(); y++) for (int x = 0; x < b.wide(); x++) out.setPixelRGBA(x, y, b.dots()[y * b.wide() + x]);
            return done = new Texture(List.of(out));
        }

        void close() {
            if (done != null) done.releaseId();
        }
    }

    private final CompletableFuture<LandBlocks.Map> map;
    final AbstractTexture blocks;
    /** For the sizes it was shown in last. */
    private final LinkedHashMap<Double, Squares> squares = new LinkedHashMap<>(8, 0.75f, true);

    private static final int SIZES = 3;

    private LandPicture(CompletableFuture<LandBlocks.Map> map, AbstractTexture blocks) {
        this.map = map;
        this.blocks = blocks;
    }

    /** What stands where on a ball of this size, worked out once for a size; null while it is not ready and nobody waits. */
    AbstractTexture squares(double radius, double rough, boolean wait) {
        Squares there = squares.get(radius);
        if (there == null) {
            if (squares.size() >= SIZES) squares.pollFirstEntry().getValue().close();
            there = new Squares(map.thenApplyAsync(m -> LandBlocks.of(m, radius, rough)));
            squares.put(radius, there);
        }
        if (there.way.isCompletedExceptionally()) return null;
        return wait || there.way.isDone() ? there.get() : null;
    }

    private void close() {
        blocks.releaseId();
        squares.values().forEach(Squares::close);
    }

    /** All that have a name, for the editor. */
    public static List<String> names() {
        return FILES.listMatchingResources(Minecraft.getInstance().getResourceManager()).keySet().stream()
                .map(FILES::fileToId)
                .map(id -> id.getNamespace().equals("mce") ? id.getPath() : id.toString())
                .sorted()
                .toList();
    }

    /** Other resources: all is made anew when it is seen again. */
    public static void forget() {
        ALL.values().forEach(o -> o.ifPresent(LandPicture::close));
        ALL.clear();
    }

    /** Null when nothing can be made of it; the author is told once in the log. */
    static LandPicture of(String land) {
        RenderSystem.assertOnRenderThread();
        return ALL.computeIfAbsent(land, LandPicture::make).orElse(null);
    }

    private static Optional<LandPicture> make(String land) {
        try {
            boolean picture = land.endsWith(".png");
            ResourceLocation id =
                    land.contains(":") ? ResourceLocation.parse(land) : ResourceLocation.fromNamespaceAndPath("mce", land);
            ResourceLocation doc = picture ? ResourceLocation.fromNamespaceAndPath("mce", Heavens.LAND) : id;
            JsonObject o;
            try (Reader r =
                    Minecraft.getInstance().getResourceManager().openAsReader(FILES.idToFile(doc))) {
                o = JsonParser.parseReader(r).getAsJsonObject();
            }
            ResourceLocation usual = ResourceLocation.parse(o.get("map").getAsString());
            for (ResourceLocation at : picture ? List.of(usual, id) : List.of(usual))
                Minecraft.getInstance().getResourceManager().getResourceOrThrow(at);
            NativeImage strip = strip(o.getAsJsonArray("blocks"));
            int[] tones = tones(strip);
            var map = CompletableFuture.supplyAsync(() -> map(picture ? blocks(read(id), read(usual), tones) : read(usual)));
            map.whenComplete((m, e) -> {
                if (e != null) LOGGER.warn("The map of land '{}' cannot be read", land, e);
            });
            return Optional.of(new LandPicture(map, new Texture(smaller(strip))));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Land '{}' cannot be shown", land, e);
            return Optional.empty();
        }
    }

    private static LandBlocks.Map map(NativeImage from) {
        try (from) {
            return new LandBlocks.Map(from.getPixelsRGBA(), from.getWidth(), from.getHeight());
        }
    }

    private static NativeImage read(ResourceLocation at) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(at)) {
            return NativeImage.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One picture beside the other, {@code id#RRGGBB} in this colour. */
    private static NativeImage strip(JsonArray names) {
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        NativeImage out = new NativeImage(BLOCKS * DOT, DOT, false);
        for (int i = 0; i < BLOCKS; i++) {
            int n = i < names.size() || i < 32 ? i : LATER[i - 32];
            String name = names.get(Math.min(n, names.size() - 1)).getAsString();
            int cut = name.indexOf('#'), tint = cut < 0 ? 0xFFFFFF : Integer.parseInt(name.substring(cut + 1), 16);
            NativeImage from = atlas.getSprite(ResourceLocation.parse(cut < 0 ? name : name.substring(0, cut)))
                    .contents()
                    .getOriginalImage();
            int wide = from.getWidth();
            int behind = behind(from, wide);
            for (int y = 0; y < DOT; y++)
                for (int x = 0; x < DOT; x++) {
                    int c = from.getPixelRGBA(x * wide / DOT, y * wide / DOT);
                    if (FastColor.ABGR32.alpha(c) < 128) c = behind;
                    out.setPixelRGBA(
                            i * DOT + x,
                            y,
                            FastColor.ABGR32.color(
                                    255,
                                    FastColor.ABGR32.blue(c) * (tint & 255) / 255,
                                    FastColor.ABGR32.green(c) * (tint >> 8 & 255) / 255,
                                    FastColor.ABGR32.red(c) * (tint >> 16 & 255) / 255));
                }
        }
        return out;
    }

    /** Between leaves there are darker leaves. */
    private static int behind(NativeImage from, int size) {
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                int c = from.getPixelRGBA(x, y);
                if (FastColor.ABGR32.alpha(c) < 128) continue;
                r += FastColor.ABGR32.red(c);
                g += FastColor.ABGR32.green(c);
                b += FastColor.ABGR32.blue(c);
                n++;
            }
        n = Math.max(1, n) * 9 / 4 + 1;
        return FastColor.ABGR32.color(255, (int) (b / n), (int) (g / n), (int) (r / n));
    }

    private static List<NativeImage> smaller(NativeImage full) {
        List<NativeImage> out = new java.util.ArrayList<>(List.of(full));
        for (int k = DOT / 2; k >= 1; k /= 2) {
            NativeImage was = out.getLast(), now = new NativeImage(BLOCKS * k, k, false);
            for (int y = 0; y < k; y++) for (int x = 0; x < BLOCKS * k; x++) now.setPixelRGBA(x, y, four(was, x, y));
            out.add(now);
        }
        return out;
    }

    private static int four(NativeImage p, int x, int y) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int sum = 0;
            for (int k = 0; k < 4; k++) sum += p.getPixelRGBA(x * 2 + (k & 1), y * 2 + (k >> 1)) >>> shift & 255;
            out |= (sum + 2) / 4 << shift;
        }
        return out;
    }

    /** The colour of every kind of ground. */
    private static int[] tones(NativeImage strip) {
        int[] tones = new int[KINDS];
        for (int k = 0; k < KINDS; k++) {
            long[] sum = new long[3];
            for (int i = 0; i < DOT * DOT; i++) {
                int c = strip.getPixelRGBA(k * DOT + i % DOT, i / DOT);
                for (int j = 0; j < 3; j++) sum[j] += c >>> j * 8 & 255;
            }
            for (int j = 0; j < 3; j++) tones[k] |= (int) (sum[j] / (DOT * DOT)) << j * 8;
        }
        return tones;
    }

    /** A plain picture as a map: the nearest kind of ground, the clouds of the usual land, no towns. */
    private static NativeImage blocks(NativeImage from, NativeImage usual, int[] tones) {
        NativeImage out = new NativeImage(usual.getWidth(), usual.getHeight(), false);
        for (int y = 0; y < out.getHeight(); y++)
            for (int x = 0; x < out.getWidth(); x++) {
                int c = from.getPixelRGBA(x * from.getWidth() / out.getWidth(), y * from.getHeight() / out.getHeight());
                int best = 0, least = Integer.MAX_VALUE;
                for (int k = 0; k < KINDS; k++) {
                    int far = 0;
                    for (int j = 0; j < 3; j++) {
                        int d = (c >>> j * 8 & 255) - (tones[k] >>> j * 8 & 255);
                        far += d * d;
                    }
                    if (far < least) {
                        least = far;
                        best = k;
                    }
                }
                int cloud = FastColor.ABGR32.alpha(usual.getPixelRGBA(x, y));
                int high = best < 3 || best == 11 ? 0 : best == 9 || best == 10 ? 90 : 22;
                out.setPixelRGBA(x, y, FastColor.ABGR32.color(cloud, 0, high, best * 16 + 8));
            }
        from.close();
        usual.close();
        return out;
    }
}
