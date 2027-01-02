package dev.mce.client.menu;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelSummary;
import net.neoforged.fml.loading.FMLPaths;

/**
 * The worlds behind the buttons of the main menu (D71). A new game is a copy of a world the author has built, without
 * anything a player did in it; the world itself is only read.
 */
public final class Worlds {
    private static final Set<String> LEFT_OUT = Set.of("playerdata", "stats", "advancements");
    private static final Set<String> FILES_LEFT_OUT = Set.of("session.lock", "level.dat_old");
    /** Deleted documents of an author are nobody else's. */
    private static final Set<String> OWN = Set.of("workspace_backup", "exported");

    private Worlds() {}

    /** The worlds that come with a modpack. */
    public static Path ready() {
        return FMLPaths.CONFIGDIR.get().resolve("mce").resolve("worlds");
    }

    /** The last one first; one that is open now is there too, but it is {@code isLocked}. */
    public static CompletableFuture<List<LevelSummary>> all() {
        var source = Minecraft.getInstance().getLevelSource();
        try {
            return source.loadLevelSummaries(source.findLevelCandidates())
                    .thenApply(l -> l.stream()
                            .filter(s -> s.isCompatible() && !s.requiresManualConversion())
                            .sorted(Comparator.comparingLong(LevelSummary::getLastPlayed)
                                    .reversed())
                            .toList());
        } catch (LevelStorageException e) {
            return CompletableFuture.completedFuture(List.of());
        }
    }

    public static void open(String id, Runnable back) {
        Minecraft.getInstance().createWorldOpenFlows().openWorld(id, back);
    }

    /** The world a new game is a copy of: one that comes with the pack, or one of the author's own. */
    public static Optional<Path> template(String name) {
        if (name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\")) return Optional.empty();
        Path packed = ready().resolve(name);
        if (Files.isRegularFile(packed.resolve("level.dat"))) return Optional.of(packed);
        Path own = Minecraft.getInstance().getLevelSource().getBaseDir().resolve(name);
        return Files.isRegularFile(own.resolve("level.dat")) ? Optional.of(own) : Optional.empty();
    }

    /** @param then gets the id of the new world, or null when it could not be made */
    public static void begin(Path template, Consumer<String> then) {
        Minecraft mc = Minecraft.getInstance();
        Path saves = mc.getLevelSource().getBaseDir();
        CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                return copy(template, saves);
                            } catch (IOException e) {
                                org.slf4j.LoggerFactory.getLogger("MCE/Look").error("No new game", e);
                                return null;
                            }
                        },
                        Util.ioPool())
                .thenAcceptAsync(then, mc);
    }

    private static String copy(Path from, Path saves) throws IOException {
        String base = from.getFileName().toString(), id = base + " 1";
        for (int i = 2; Files.exists(saves.resolve(id)); i++) id = base + " " + i;
        Path to = saves.resolve(id);
        clean(from, to);
        Path level = to.resolve("level.dat");
        CompoundTag all = NbtIo.readCompressed(level, NbtAccounter.unlimitedHeap());
        all.getCompound("Data").remove("Player");
        all.getCompound("Data").putString("LevelName", id);
        NbtIo.writeCompressed(all, level);
        return id;
    }

    /** A folder with all that is in it. */
    static void drop(Path dir) throws IOException {
        List<Path> all;
        try (java.util.stream.Stream<Path> s = Files.walk(dir)) {
            all = s.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path p : all) Files.deleteIfExists(p);
    }

    private static boolean out(Path dir, Path from) {
        String name = dir.getFileName().toString();
        if (from.equals(dir.getParent())) return LEFT_OUT.contains(name);
        return from.resolve("mce").equals(dir.getParent()) && OWN.contains(name);
    }

    /**
     * Copies a world without what belongs to its players. What its author has done there while playing goes back as soon as
     * the copy is opened (D290): the save knows how all of it was, so it comes along.
     */
    public static void clean(Path from, Path to) throws IOException {
        Files.walkFileTree(from, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                if (out(dir, from)) return FileVisitResult.SKIP_SUBTREE;
                Files.createDirectories(to.resolve(from.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                String name = file.getFileName().toString();
                if (!FILES_LEFT_OUT.contains(name) && !name.startsWith("mce_story_backup_"))
                    Files.copy(file, to.resolve(from.relativize(file).toString()));
                return FileVisitResult.CONTINUE;
            }
        });
        Files.deleteIfExists(to.resolve("mce").resolve(dev.mce.runtime.save.TrialWorld.FILE));
        dev.mce.runtime.save.Beginning.mark(to);
    }
}
