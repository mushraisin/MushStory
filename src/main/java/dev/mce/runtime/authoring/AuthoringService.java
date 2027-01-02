package dev.mce.runtime.authoring;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.pack.McePack;
import dev.mce.data.pack.StoryWriter;
import dev.mce.data.validate.Issue;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.story.StoryManager;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server half of the editor (ARCHITECTURE §2.2, D14): world workspace files, fork, export and
 * import of {@code .mcepack}, and validated document saves with hot reload. Knows no UI.
 */
public final class AuthoringService {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Authoring");
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final StoryManager stories;
    private final String mceVersion;
    private final EditLeases leases = new EditLeases(System::currentTimeMillis);
    private final SceneBuilder builder;
    private final EditorService editor = new EditorService(this);

    public EditorService editor() {
        return editor;
    }

    public AuthoringService(StoryManager stories, String mceVersion) {
        this.stories = stories;
        this.mceVersion = mceVersion;
        this.builder = new SceneBuilder(stories::current, this);
    }

    public SceneBuilder builder() {
        return builder;
    }

    public EditLeases leases() {
        return leases;
    }

    public static Path project(MinecraftServer server, String ns) {
        return StoryManager.workspaceRoot(server).resolve(ns);
    }

    public static Path exportDir() {
        return FMLPaths.CONFIGDIR.get().resolve("mce").resolve("exported");
    }

    public static Path libraryDir() {
        return FMLPaths.CONFIGDIR.get().resolve("mce").resolve("library");
    }

    /** Copies the loaded story of {@code ns} into the workspace in canonical form. */
    public int fork(MinecraftServer server, String ns, boolean replace) throws IOException {
        Path dir = project(server, ns);
        if (Files.exists(dir)) {
            if (!replace) throw new IOException("workspace " + ns + " exists");
            backup(server, ns);
        }
        Map<String, byte[]> files = withImages(server, ns, StoryWriter.write(stories.current(), ns));
        if (files.isEmpty()) throw new IOException("no story files in namespace " + ns);
        writeAll(dir, files);
        stories.rebuild(server);
        return files.size();
    }

    /** Adds the story images (PNGs and sounds under data/<ns>/mce/) from the datapacks. */
    private static Map<String, byte[]> withImages(MinecraftServer server, String ns, Map<String, byte[]> files)
            throws IOException {
        Map<String, byte[]> out = new java.util.TreeMap<>(files);
        var found = server.getResourceManager()
                .listResources(
                        "mce",
                        rl -> rl.getNamespace().equals(ns)
                                && (rl.getPath().endsWith(".png")
                                        || dev.mce.runtime.story.StorySounds.is(rl.getPath())));
        for (var e : found.entrySet()) {
            try (var in = e.getValue().open()) {
                out.putIfAbsent("data/" + ns + "/" + e.getKey().getPath(), in.readAllBytes());
            }
        }
        return out;
    }

    /** Exports the workspace project (or the loaded story if there is none) to {@code config/mce/exported}. */
    public Path export(MinecraftServer server, String ns, String version) throws IOException {
        Path dir = project(server, ns);
        // the workspace may hold only the edited files of a datapack story: export the whole story
        // and let the workspace files win byte for byte
        Map<String, byte[]> files = withImages(server, ns, StoryWriter.write(stories.current(), ns));
        if (Files.isDirectory(dir)) files.putAll(McePack.collect(dir, ns));
        if (files.isEmpty()) throw new IOException("nothing to export for " + ns);
        Path out = exportDir().resolve(ns + "-" + version + ".mcepack");
        Files.createDirectories(out.getParent());
        var manifest = McePack.manifest(ns, version, mceVersion, Instant.now().toString(), files);
        try (OutputStream o = Files.newOutputStream(out)) {
            McePack.write(manifest, files, o);
        }
        LOGGER.info("Exported {} ({} files) to {}", ns, files.size(), out);
        return out;
    }

    /** Imports a pack from the library or export folder into the workspace; the old copy is backed up. */
    public McePack.Contents importPack(MinecraftServer server, String fileName) throws IOException {
        Path file = find(fileName).orElseThrow(() -> new IOException("no pack named " + fileName));
        McePack.Contents contents;
        try (InputStream in = Files.newInputStream(file)) {
            contents = McePack.read(in);
        }
        String ns = contents.manifest().namespace();
        if (!ResourceLocation.isValidNamespace(ns)) throw new IOException("bad namespace in manifest: " + ns);
        Path dir = project(server, ns);
        if (Files.exists(dir)) backup(server, ns);
        McePack.extract(contents, dir);
        stories.rebuild(server);
        return contents;
    }

    public List<String> packs() throws IOException {
        List<String> out = new ArrayList<>();
        for (Path d : new Path[] {libraryDir(), exportDir()}) {
            if (!Files.isDirectory(d)) continue;
            try (Stream<Path> s = Files.list(d)) {
                s.filter(p -> p.toString().endsWith(".mcepack"))
                        .forEach(p -> out.add(p.getFileName().toString()));
            }
        }
        return out.stream().sorted().distinct().toList();
    }

    Optional<Path> find(String name) {
        if (name.contains("/") || name.contains("\\") || name.contains("..")) return Optional.empty();
        String file = name.endsWith(".mcepack") ? name : name + ".mcepack";
        for (Path d : new Path[] {libraryDir(), exportDir()}) {
            Path p = d.resolve(file);
            if (Files.isRegularFile(p)) return Optional.of(p);
        }
        return Optional.empty();
    }

    /**
     * Saves one document into the workspace after validating it together with the whole story.
     * Returns the errors of that document; nothing is written when there are any.
     */
    public List<Issue> save(MinecraftServer server, ResourceLocation id, FileKind kind, JsonObject json)
            throws IOException {
        return save(server, id, kind, json, Map.of());
    }

    /** One document on its way into the workspace. */
    public record Doc(ResourceLocation id, FileKind kind, JsonObject json) {}

    /** Saves a document with its new text (locale -> key -> line); on errors nothing is written. */
    public List<Issue> save(
            MinecraftServer server,
            ResourceLocation id,
            FileKind kind,
            JsonObject json,
            Map<String, Map<String, String>> text)
            throws IOException {
        return save(server, id.getNamespace(), List.of(new Doc(id, kind, json)), text);
    }

    /** Several documents of one story at once: they are looked at together, and all of them are written or none. */
    public List<Issue> save(MinecraftServer server, String ns, List<Doc> docs, Map<String, Map<String, String>> text)
            throws IOException {
        List<RawFile> files = new ArrayList<>(stories.lastFiles(server));
        Set<String> names = new java.util.HashSet<>();
        for (Doc d : docs) {
            RawFile candidate = new RawFile(d.id, d.kind, RawFile.Origin.WORKSPACE, "editor", Optional.of(d.json), Optional.empty());
            files.removeIf(f -> f.id().equals(d.id) && f.kind() == d.kind);
            files.add(candidate);
            names.add(candidate.display());
        }
        for (var t : text.entrySet()) {
            ResourceLocation lang = ResourceLocation.fromNamespaceAndPath(ns, t.getKey());
            JsonObject table = textTable(server, ns, t.getKey(), t.getValue());
            files.removeIf(f -> f.id().equals(lang) && f.kind() == FileKind.LANG);
            files.add(new RawFile(
                    lang, FileKind.LANG, RawFile.Origin.WORKSPACE, "editor", Optional.of(table), Optional.empty()));
        }
        StoryRegistry check = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(files, 0);
        List<Issue> mine = check.report().issues().stream()
                .filter(i -> i.severity() == dev.mce.data.validate.Severity.ERROR)
                .filter(i -> names.contains(i.file()))
                .toList();
        if (!mine.isEmpty()) return mine;
        for (var t : text.entrySet()) writeText(server, ns, t.getKey(), t.getValue());
        var gson = new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        for (Doc d : docs) {
            Path target = project(server, ns).resolve(relative(d.id, d.kind));
            Files.createDirectories(target.getParent());
            Files.writeString(target, gson.toJson(d.json) + "\n", StandardCharsets.UTF_8);
        }
        stories.rebuild(server);
        return List.of();
    }

    private static Path langFile(MinecraftServer server, String ns, String locale) {
        return project(server, ns).resolve("data/" + ns + "/mce/lang/" + locale + ".json");
    }

    /** All text of {@code ns} in one locale with {@code lines} applied on top. */
    private JsonObject textTable(MinecraftServer server, String ns, String locale, Map<String, String> lines)
            throws IOException {
        Path file = langFile(server, ns, locale);
        Map<String, String> table = new java.util.TreeMap<>();
        String prefix = "mce.story." + ns + ".";
        stories.current().lang().getOrDefault(locale, Map.of()).forEach((k, v) -> {
            if (k.startsWith(prefix)) table.put(k, v);
        });
        if (Files.isRegularFile(file)) {
            parse(Files.readString(file, StandardCharsets.UTF_8))
                    .entrySet()
                    .forEach(e -> table.put(e.getKey(), e.getValue().getAsString()));
        }
        table.putAll(lines);
        JsonObject o = new JsonObject();
        table.forEach(o::addProperty);
        return o;
    }

    /**
     * Merges {@code lines} into the workspace lang file of {@code ns}. A new workspace file starts
     * from the loaded text of that namespace, since it replaces the datapack file with the same id.
     */
    public void writeText(MinecraftServer server, String ns, String locale, Map<String, String> lines)
            throws IOException {
        if (lines.isEmpty() || !locale.matches("[a-z]{2,3}_[a-z]{2,4}")) return;
        Path file = langFile(server, ns, locale);
        JsonObject o = textTable(server, ns, locale, lines);
        Files.createDirectories(file.getParent());
        Files.writeString(
                file,
                new com.google.gson.GsonBuilder()
                                .setPrettyPrinting()
                                .disableHtmlEscaping()
                                .create()
                                .toJson(o) + "\n",
                StandardCharsets.UTF_8);
    }

    static String relative(ResourceLocation id, FileKind kind) {
        String base = "data/" + id.getNamespace() + "/mce/";
        return switch (kind) {
            case PROJECT -> base + "project.json";
            case VARIABLES -> base + "variables.json";
            case SCENE -> base + "scenes/" + id.getPath() + ".json";
            case DIALOGUE -> base + "dialogues/" + id.getPath() + ".json";
            case NPC -> base + "npcs/" + id.getPath() + ".json";
            case QUEST -> base + "quests/" + id.getPath() + ".json";
            case NOTE -> base + "notes/" + id.getPath() + ".json";
            case ROLE -> base + "roles/" + id.getPath() + ".json";
            case REALM -> base + "realms/" + id.getPath() + ".json";
            case FOLK -> base + "folks/" + id.getPath() + ".json";
            case PANEL -> base + "panels/" + id.getPath() + ".json";
            case EFFECT -> base + "effects/" + id.getPath() + ".json";
            case TRIGGER -> base + "triggers/" + id.getPath() + ".json";
            case ANIMATION -> base + "animations/" + id.getPath() + ".json";
            case LANG -> base + "lang/" + id.getPath() + ".json";
        };
    }

    /** Moves the story out of the workspace; the name of the folder it lies in now. */
    String backup(MinecraftServer server, String ns) throws IOException {
        Path dir = project(server, ns);
        Path all = Removal.backups(server), bak = all.resolve(ns + "-" + STAMP.format(Instant.now()));
        for (int n = 2; Files.exists(bak); n++) bak = all.resolve(ns + "-" + STAMP.format(Instant.now()) + "-" + n);
        Files.createDirectories(bak.getParent());
        Files.move(dir, bak);
        LOGGER.info("Backed up workspace {} to {}", ns, bak);
        return bak.getFileName().toString();
    }

    private static void writeAll(Path dir, Map<String, byte[]> files) throws IOException {
        for (var e : files.entrySet()) {
            Path p = dir.resolve(e.getKey()).normalize();
            if (!p.startsWith(dir)) throw new IOException("unsafe path " + e.getKey());
            Files.createDirectories(p.getParent());
            Files.write(p, e.getValue());
        }
    }

    static JsonObject parse(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }
}
