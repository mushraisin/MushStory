package dev.mce.client.look;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * What the author has made otherwise (D197): files of {@code config/mce/look/assets} lie over those of the game, of the mod
 * and of every resource pack. So every picture, word and sound of a mechanic can be another one, and the mechanic does not
 * know of it. The editor writes them, {@link LookFiles#pack} gives them away as a resource pack.
 */
public final class Layer {
    private static final String ID = "mce_look";
    private static final Path ROOT = FMLPaths.CONFIGDIR.get().resolve("mce").resolve("look");

    private Layer() {}

    public static void listen(IEventBus modBus) {
        modBus.addListener(AddPackFindersEvent.class, e -> {
            if (e.getPackType() != PackType.CLIENT_RESOURCES) return;
            var info = new PackLocationInfo(
                    ID, Component.translatable("mce.look.layer"), PackSource.BUILT_IN, Optional.empty());
            var what = new Pack.Metadata(
                    Component.translatable("mce.look.layer.about"),
                    PackCompatibility.COMPATIBLE,
                    FeatureFlagSet.of(),
                    List.of(),
                    true);
            var over = new PackSelectionConfig(true, Pack.Position.TOP, true);
            e.addRepositorySource(to -> to.accept(new Pack(info, new Opener(), what, over)));
        });
    }

    private static final class Opener implements Pack.ResourcesSupplier {
        @Override
        public PackResources openPrimary(PackLocationInfo info) {
            return new Folder(info);
        }

        @Override
        public PackResources openFull(PackLocationInfo info, Pack.Metadata m) {
            return new Folder(info);
        }
    }

    /** Looks into the folder each time, so a new file is there at once. */
    private static final class Folder extends PathPackResources {
        Folder(PackLocationInfo info) {
            super(info, ROOT);
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            if (type != PackType.CLIENT_RESOURCES) return Set.of();
            Set<String> all = new java.util.TreeSet<>(super.getNamespaces(type));
            all.add("mce");
            all.add("minecraft");
            return all;
        }
    }

    // --- one file ---

    public static Path file(ResourceLocation id) {
        Path assets = ROOT.resolve("assets"), p = assets.resolve(id.getNamespace()).resolve(id.getPath()).normalize();
        if (!p.startsWith(assets)) throw new IllegalArgumentException(id.toString());
        return p;
    }

    public static boolean has(ResourceLocation id) {
        return Files.isRegularFile(file(id));
    }

    public static void put(ResourceLocation id, byte[] what) throws IOException {
        Path to = file(id);
        Files.createDirectories(to.getParent());
        Path part = to.resolveSibling(to.getFileName() + ".part");
        Files.write(part, what);
        Files.move(part, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /** What the mod or a pack has there again. */
    public static void drop(ResourceLocation id) throws IOException {
        Files.deleteIfExists(file(id));
    }

    /** The file as it is without the author, or null. */
    public static byte[] usual(ResourceLocation id) throws IOException {
        var all = Minecraft.getInstance().getResourceManager().getResourceStack(id);
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).sourcePackId().equals(ID)) continue;
            try (InputStream in = all.get(i).open()) {
                return in.readAllBytes();
            }
        }
        return null;
    }

    public static byte[] now(ResourceLocation id) throws IOException {
        return has(id) ? Files.readAllBytes(file(id)) : usual(id);
    }

    /**
     * Shows a changed picture at once.
     *
     * @return false when it is a part of a large picture of the game: then everything has to be read again
     */
    public static boolean show(ResourceLocation id) {
        Minecraft.getInstance().getTextureManager().release(id);
        return !id.getPath().startsWith("textures/gui/sprites/")
                && !id.getPath().startsWith("textures/item/")
                && !id.getPath().startsWith("textures/block/");
    }

    /** All pictures of the mod, by the folder they are in. */
    public static Map<String, List<ResourceLocation>> pictures() {
        Map<String, List<ResourceLocation>> out = new TreeMap<>();
        Minecraft.getInstance()
                .getResourceManager()
                .listResources("textures", f -> f.getNamespace().equals("mce") && f.getPath().endsWith(".png"))
                .keySet()
                .stream()
                .sorted()
                .forEach(f -> out.computeIfAbsent(folder(f), k -> new java.util.ArrayList<>()).add(f));
        return out;
    }

    /** {@code gui/duel} of {@code textures/gui/duel/moon.png}. */
    static String folder(ResourceLocation id) {
        String p = id.getPath().substring("textures/".length());
        int end = p.lastIndexOf('/');
        return end < 0 ? "" : p.substring(0, end);
    }
}
