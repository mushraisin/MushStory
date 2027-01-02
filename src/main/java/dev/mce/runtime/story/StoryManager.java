package dev.mce.runtime.story;

import dev.mce.data.StoryRegistry;
import dev.mce.data.load.DirectorySource;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.ResourceManagerSource;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.Issue;
import dev.mce.data.validate.KnownIds;
import dev.mce.data.validate.Severity;
import dev.mce.data.validate.ValidationReport;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns the current {@link StoryRegistry}. Datapack files are read by a reload listener; world
 * workspace files (D4) are added when the server is known, because the first datapack load
 * happens before the server object exists. Each build swaps an immutable snapshot (§4.1).
 */
public final class StoryManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Story");
    private static final int LOGGED_ISSUES = 50;

    private final StoryLoader loader = new StoryLoader(JsonMigrator.standard(), new RegistryIds());
    private volatile StoryRegistry current = StoryRegistry.EMPTY;
    private volatile List<RawFile> datapackFiles = List.of();
    private int revision;
    private final List<java.util.function.BiConsumer<MinecraftServer, StoryRegistry>> rebuildListeners =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Called on the server thread after every rebuild (lang sync, editor refresh). */
    public void addRebuildListener(java.util.function.BiConsumer<MinecraftServer, StoryRegistry> listener) {
        rebuildListeners.add(listener);
    }

    public StoryRegistry current() {
        return current;
    }

    public void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new Listener());
    }

    public void onServerStarting(ServerStartingEvent event) {
        rebuild(event.getServer());
    }

    public void onServerStopped(ServerStoppedEvent event) {
        current = StoryRegistry.EMPTY;
        datapackFiles = List.of();
    }

    /** Re-reads the workspace and rebuilds from the last datapack files. Server thread. */
    public ValidationReport rebuild(MinecraftServer server) {
        List<RawFile> files = new ArrayList<>(datapackFiles);
        if (server != null) files.addAll(readWorkspace(workspaceRoot(server)));
        StoryRegistry next = loader.load(files, ++revision);
        current = next;
        log(next.report());
        if (server != null) rebuildListeners.forEach(l -> l.accept(server, next));
        return next.report();
    }

    /** All files of the last build: datapacks plus the workspace as read now (editor checks). */
    public List<RawFile> lastFiles(MinecraftServer server) {
        List<RawFile> files = new ArrayList<>(datapackFiles);
        if (server != null) files.addAll(readWorkspace(workspaceRoot(server)));
        return files;
    }

    public static Path workspaceRoot(MinecraftServer server) {
        // in a trial one works on the stories of the real world (D290)
        Path world = dev.mce.runtime.save.TrialWorld.of(server).orElseGet(() -> server.getWorldPath(LevelResource.ROOT));
        return world.resolve("mce").resolve("workspace");
    }

    private static List<RawFile> readWorkspace(Path root) {
        if (!Files.isDirectory(root)) return List.of();
        List<RawFile> out = new ArrayList<>();
        try (Stream<Path> projects = Files.list(root)) {
            for (Path p : projects.filter(Files::isDirectory).sorted().toList()) {
                out.addAll(new DirectorySource(p, RawFile.Origin.WORKSPACE, "workspace/" + p.getFileName()).read());
            }
        } catch (IOException | RuntimeException e) {
            // A broken workspace must not stop the server from starting (pillar 6).
            LOGGER.error("Cannot read MCE workspace {}", root, e);
        }
        return out;
    }

    private static void log(ValidationReport r) {
        LOGGER.info(
                "Story data: {} files, {} errors, {} warnings ({} ms)",
                r.files(),
                r.count(Severity.ERROR),
                r.count(Severity.WARNING),
                r.millis());
        int shown = 0;
        for (Issue i : r.issues()) {
            if (i.severity() == Severity.INFO) continue;
            if (shown++ >= LOGGED_ISSUES) {
                LOGGER.warn("... more issues not shown; run /mce validate");
                break;
            }
            if (i.severity() == Severity.ERROR) LOGGER.error(i.describe());
            else LOGGER.warn(i.describe());
        }
    }

    /** Prepare (off-thread) reads and parses JSON; apply (game thread) rebuilds the registry. */
    private final class Listener extends SimplePreparableReloadListener<List<RawFile>> {
        @Override
        protected List<RawFile> prepare(ResourceManager manager, ProfilerFiller profiler) {
            return new ResourceManagerSource(manager).read();
        }

        @Override
        protected void apply(List<RawFile> files, ResourceManager manager, ProfilerFiller profiler) {
            datapackFiles = List.copyOf(files);
            rebuild(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer());
        }
    }

    private static final class RegistryIds implements KnownIds {
        @Override
        public boolean any(net.minecraft.resources.ResourceLocation id) {
            return item(id)
                    || entity(id)
                    || particle(id)
                    || BuiltInRegistries.BLOCK.containsKey(id)
                    || BuiltInRegistries.MOB_EFFECT.containsKey(id)
                    || BuiltInRegistries.SOUND_EVENT.containsKey(id);
        }

        @Override
        public boolean item(net.minecraft.resources.ResourceLocation id) {
            return BuiltInRegistries.ITEM.containsKey(id);
        }

        @Override
        public boolean entity(net.minecraft.resources.ResourceLocation id) {
            return BuiltInRegistries.ENTITY_TYPE.containsKey(id);
        }

        @Override
        public boolean particle(net.minecraft.resources.ResourceLocation id) {
            return BuiltInRegistries.PARTICLE_TYPE.containsKey(id);
        }
    }
}
