package dev.mce.runtime.authoring;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.RawFile;
import dev.mce.data.model.VariableDecl;
import dev.mce.runtime.command.ResetCommand;
import dev.mce.runtime.net.EditorPayloads;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.story.StoryManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Takes parts of a story or all of it away for real (D210): the file, its words, its characters in the world, what
 * runs of it and the progress. What was taken away lies in {@code workspace_backup} and can be brought back.
 */
public final class Removal {
    /** The kind the editor asks with when it means a whole story. */
    static final String STORY = "story";

    private Removal() {}

    // --- before: what would go, and who needs it ---

    public static JsonObject uses(ServerPlayer p, String kind, String id, UnaryOperator<String> words) {
        StoryRegistry r = MceServices.get().stories().current();
        JsonObject out = new JsonObject();
        out.addProperty("kind", kind);
        out.addProperty("id", id);
        if (kind.equals(STORY)) {
            int own = 0;
            for (FileKind k : EditorService.KINDS)
                for (ResourceLocation doc : EditorService.defs(r, k).keySet())
                    if (doc.getNamespace().equals(id) && Files.exists(EditorService.file(p, k, doc))) own++;
            out.addProperty("own", Files.isDirectory(AuthoringService.project(p.server, id)));
            out.addProperty("parts", own);
            out.addProperty("stands", standing(p.server, npc -> npc.getNamespace().equals(id)));
            out.addProperty("pack", packed(p.server, f -> f.id().getNamespace().equals(id)));
            out.add("uses", new JsonArray());
            return out;
        }
        FileKind k = EditorService.kind(kind).orElseThrow();
        ResourceLocation doc = ResourceLocation.parse(id);
        out.addProperty("own", Files.exists(EditorService.file(p, k, doc)));
        out.addProperty("stands", k == FileKind.NPC ? standing(p.server, doc::equals) : 0);
        out.addProperty("pack", packed(p.server, f -> f.kind() == k && f.id().equals(doc)));
        out.add("uses", users(r, k, doc, words));
        return out;
    }

    /** All documents that name this one. */
    private static JsonArray users(StoryRegistry r, FileKind kind, ResourceLocation id, UnaryOperator<String> words) {
        Map<String, Map<String, JsonElement>> docs = new LinkedHashMap<>();
        for (FileKind k : EditorService.KINDS) {
            Map<String, JsonElement> all = new TreeMap<>();
            EditorService.defs(r, k).forEach((doc, def) -> all.put(doc.toString(), EditorService.encode(k, def)));
            docs.put(k.label, all);
        }
        Set<String> names = new HashSet<>();
        if (kind == FileKind.VARIABLES) {
            VariableDecl.File file = SingleFiles.variables(r).get(id);
            if (file != null) file.variables().forEach(v -> names.add(v.id().toString()));
        } else names.add(id.toString());
        // a talk and a scene may be called the same, so only what the map of the story ties to it counts
        Set<String> tied = null;
        if (StoryMap.KINDS.contains(kind.label) && kind != FileKind.NPC && kind != FileKind.PROJECT) {
            Map<String, Map<String, JsonElement>> main = new LinkedHashMap<>();
            StoryMap.KINDS.forEach(k -> main.put(k, docs.get(k)));
            tied = new HashSet<>();
            String me = StoryMap.node(kind.label, id.toString());
            for (StoryMap.Link l : new StoryMap(main).links()) {
                if (l.from().equals(me)) tied.add(l.to());
                if (l.to().equals(me)) tied.add(l.from());
            }
        }
        JsonArray out = new JsonArray();
        for (var k : docs.entrySet())
            for (var d : k.getValue().entrySet()) {
                boolean itself = k.getKey().equals(kind.label) && d.getKey().equals(id.toString());
                if (itself || tied != null && !tied.contains(StoryMap.node(k.getKey(), d.getKey()))) continue;
                if (!names(d.getValue(), names)) continue;
                JsonObject o = new JsonObject();
                o.addProperty("kind", k.getKey());
                o.addProperty("id", d.getKey());
                FileKind of = EditorService.kind(k.getKey()).orElseThrow();
                ResourceLocation doc = ResourceLocation.parse(d.getKey());
                DocNames.put(o, of, doc, EditorService.defs(r, of).get(doc), words);
                out.add(o);
            }
        return out;
    }

    private static boolean names(JsonElement e, Set<String> what) {
        if (e.isJsonObject())
            return e.getAsJsonObject().entrySet().stream().anyMatch(x -> names(x.getValue(), what));
        if (e.isJsonArray()) return e.getAsJsonArray().asList().stream().anyMatch(x -> names(x, what));
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) return false;
        String s = e.getAsString();
        int part = s.indexOf('#');
        return what.contains(part > 0 ? s.substring(0, part) : s);
    }

    private static int standing(MinecraftServer server, Predicate<ResourceLocation> which) {
        int n = 0;
        for (JsonElement e : NpcPlaces.list(server))
            if (which.test(ResourceLocation.parse(e.getAsJsonObject().get("id").getAsString()))) n++;
        return n;
    }

    /** A data pack has it too, so it can be seen again without the own copy. */
    private static boolean packed(MinecraftServer server, Predicate<RawFile> which) {
        return MceServices.get().stories().lastFiles(server).stream()
                .anyMatch(f -> f.origin() == RawFile.Origin.DATAPACK && which.test(f));
    }

    // --- away with it ---

    static String answer(ServerPlayer p, EditorPayloads.Request r) throws IOException {
        return r.action().equals("delete") ? delete(p, r.kind(), r.id()) : undelete(p, r.kind(), r.id());
    }

    public static String delete(ServerPlayer p, String kind, String id) throws IOException {
        return kind.equals(STORY)
                ? story(p, id)
                : part(p.server, EditorService.kind(kind).orElseThrow(), ResourceLocation.parse(id));
    }

    private static String part(MinecraftServer server, FileKind k, ResourceLocation id) throws IOException {
        Path file = file(server, k, id);
        if (!Files.exists(file)) return "mce.editor.not_workspace:" + id;
        boolean pack = packed(server, f -> f.kind() == k && f.id().equals(id));
        JsonObject kept = new JsonObject();
        String doc = Files.readString(file, StandardCharsets.UTF_8);
        kept.addProperty("doc", doc);
        quit(server, k, id);
        if (!pack) {
            if (k == FileKind.NPC) kept.add("stands", NpcPlaces.clear(server, id::equals));
            if (k == FileKind.QUEST) MceServices.get().quests().forget(id::equals);
            kept.add("text", words(server, k, id, doc));
        }
        write(trash(server, k.label, id), kept);
        Files.delete(file);
        MceServices.get().stories().rebuild(server);
        return (pack ? "mce.editor.deleted_pack:" : "mce.editor.deleted:") + id;
    }

    private static String story(ServerPlayer p, String ns) throws IOException {
        MinecraftServer server = p.server;
        if (!ResourceLocation.isValidNamespace(ns) || !Files.isDirectory(AuthoringService.project(server, ns)))
            return "mce.editor.not_workspace:" + ns;
        Predicate<ResourceLocation> mine = id -> id.getNamespace().equals(ns);
        boolean pack = packed(server, f -> mine.test(f.id()));
        for (ServerPlayer one : server.getPlayerList().getPlayers()) ResetCommand.reset(one, ns);
        JsonObject kept = new JsonObject();
        if (!pack) {
            MceServices.get().quests().forget(mine); // also of those who are not here now
            MceServices.get().scenes().stopAll(mine);
            kept.add("stands", NpcPlaces.clear(server, mine));
        }
        kept.addProperty("dir", MceServices.get().authoring().backup(server, ns));
        write(trash(server, STORY, ResourceLocation.fromNamespaceAndPath(ns, STORY)), kept);
        MceServices.get().stories().rebuild(server);
        return (pack ? "mce.editor.deleted_pack:" : "mce.editor.deleted:") + ns;
    }

    /** What runs of it is over. */
    private static void quit(MinecraftServer server, FileKind k, ResourceLocation id) {
        var s = MceServices.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (k == FileKind.DIALOGUE
                    && s.dialogues().session(p.getUUID()).filter(d -> d.id().equals(id)).isPresent()) s.dialogues().stop(p);
        }
        if (k == FileKind.SCENE) s.scenes().stopAll(id::equals);
    }

    /** Takes the words only this document has out of the language files; returns them. */
    private static JsonObject words(MinecraftServer server, FileKind kind, ResourceLocation id, String doc)
            throws IOException {
        Set<String> mine = new HashSet<>(), others = new HashSet<>();
        mine.add(DocNames.key(kind.label, id));
        SingleFiles.collectKeys(AuthoringService.parse(doc), mine::add);
        StoryRegistry r = MceServices.get().stories().current();
        for (FileKind k : EditorService.KINDS)
            EditorService.defs(r, k).forEach((other, def) -> {
                boolean itself = k == kind && other.equals(id);
                if (!itself && other.getNamespace().equals(id.getNamespace()))
                    SingleFiles.collectKeys(EditorService.encode(k, def), others::add);
            });
        mine.removeAll(others);
        JsonObject out = new JsonObject();
        Path dir = AuthoringService.project(server, id.getNamespace())
                .resolve("data/" + id.getNamespace() + "/mce/lang");
        if (!Files.isDirectory(dir)) return out;
        List<Path> tables;
        try (Stream<Path> all = Files.list(dir)) {
            tables = all.filter(f -> f.toString().endsWith(".json")).toList();
        }
        for (Path f : tables) {
            JsonObject table = AuthoringService.parse(Files.readString(f, StandardCharsets.UTF_8));
            JsonObject taken = new JsonObject();
            for (String key : mine) if (table.has(key)) taken.add(key, table.remove(key));
            if (taken.isEmpty()) continue;
            write(f, table);
            out.add(f.getFileName().toString().replace(".json", ""), taken);
        }
        return out;
    }

    // --- and back ---

    public static String undelete(ServerPlayer p, String kind, String id) throws IOException {
        MinecraftServer server = p.server;
        boolean whole = kind.equals(STORY);
        ResourceLocation doc = whole ? ResourceLocation.fromNamespaceAndPath(id, STORY) : ResourceLocation.parse(id);
        Path from = trash(server, kind, doc);
        if (!Files.exists(from)) return "mce.editor.undelete_none:" + id;
        JsonObject kept = AuthoringService.parse(Files.readString(from, StandardCharsets.UTF_8));
        Path to = whole
                ? AuthoringService.project(server, id)
                : file(server, EditorService.kind(kind).orElseThrow(), doc);
        if (Files.exists(to)) return "mce.editor.undelete_taken:" + id;
        Files.createDirectories(to.getParent());
        if (whole)
            Files.move(backups(server).resolve(kept.get("dir").getAsString()), to);
        else {
            Files.writeString(to, kept.get("doc").getAsString(), StandardCharsets.UTF_8);
            if (kept.has("text"))
                for (var locale : kept.getAsJsonObject("text").entrySet()) {
                    Map<String, String> lines = new TreeMap<>();
                    locale.getValue().getAsJsonObject().entrySet()
                            .forEach(l -> lines.put(l.getKey(), l.getValue().getAsString()));
                    MceServices.get().authoring().writeText(server, doc.getNamespace(), locale.getKey(), lines);
                }
        }
        Files.delete(from);
        MceServices.get().stories().rebuild(server);
        if (kept.has("stands")) NpcPlaces.again(server, kept.getAsJsonArray("stands"));
        return "mce.editor.undeleted:" + id;
    }

    // --- files ---

    private static Path file(MinecraftServer server, FileKind k, ResourceLocation id) {
        return AuthoringService.project(server, id.getNamespace()).resolve(AuthoringService.relative(id, k));
    }

    static Path backups(MinecraftServer server) {
        return StoryManager.workspaceRoot(server).getParent().resolve("workspace_backup");
    }

    private static Path trash(MinecraftServer server, String kind, ResourceLocation id) {
        return backups(server).resolve("deleted").resolve(id.getNamespace()).resolve(kind).resolve(id.getPath() + ".json");
    }

    private static void write(Path to, JsonObject what) throws IOException {
        Files.createDirectories(to.getParent());
        String json = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(what);
        Files.writeString(to, json + "\n", StandardCharsets.UTF_8);
    }
}
