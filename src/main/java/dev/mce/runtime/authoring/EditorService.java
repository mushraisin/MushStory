package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.NoteDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.VariableDecl;
import dev.mce.data.validate.Issue;
import dev.mce.runtime.net.EditorPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.play.LandLook;
import dev.mce.runtime.stage.Stages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server half of the in-game story editor (M7b, D16): lists documents, sends one with its text
 * in the author's language, saves edits (validated, text written to the lang files), deletes
 * parts of it (see {@link Removal}) and starts things for a quick test. Ops only.
 */
public final class EditorService {
    /** Kinds the editor works with, in tab order. */
    public static final List<FileKind> KINDS = List.of(
            FileKind.PROJECT,
            FileKind.DIALOGUE,
            FileKind.NPC,
            FileKind.QUEST,
            FileKind.NOTE,
            FileKind.SCENE,
            FileKind.ANIMATION,
            FileKind.EFFECT,
            FileKind.TRIGGER,
            FileKind.VARIABLES);

    private final AuthoringService authoring;
    private final Map<UUID, Parts> uploads = new HashMap<>();
    private final Map<UUID, LandLook> lands = new HashMap<>();
    private record Parts(int token, byte[][] data) {}

    public EditorService(AuthoringService authoring) { this.authoring = authoring; }

    private static StoryRegistry registry() {
        return MceServices.get().stories().current();
    }

    public void onRequest(ServerPlayer p, EditorPayloads.Request r) {
        if (!p.hasPermissions(2)) return;
        try {
            switch (r.action()) {
                case "list" -> reply(p, "list", list(p));
                case "open" ->
                    kind(r.kind()).ifPresent(k -> reply(p, "doc", open(p, k, ResourceLocation.parse(r.id()))));
                case "map" -> reply(p, "map", map(p));
                case "uses" -> {
                    String locale = p.clientInformation().language();
                    reply(p, "uses", Removal.uses(p, r.kind(), r.id(), key -> textOf(registry(), locale, key)));
                }
                case "delete", "undelete" -> {
                    var other = lease(p, r.id().split(":")[0]);
                    result(p, other.isPresent() ? other.get() : Removal.answer(p, r), List.of());
                    reply(p, "list", list(p));
                }
                case "play" -> kind(r.kind()).ifPresent(k -> result(p, play(p, k, r.id()), List.of()));
                case "declare" -> { // the kind is the type of the variable
                    ResourceLocation id = ResourceLocation.parse(r.id());
                    var other = lease(p, id.getNamespace());
                    String said = other.isPresent()
                            ? other.get()
                            : SingleFiles.declare(authoring, p.server, registry(), id, r.kind());
                    result(p, said, List.of());
                    reply(p, "list", list(p));
                }
                case "state" -> reply(p, "state", StoryState.answer(p, r.kind(), r.id()));
                case "untry" -> TryOut.end(p);
                case "packs" -> reply(p, "packs", PackFiles.answer(authoring, p, r.kind(), r.id()));
                case "close" -> authoring.leases().release(r.id(), p.getUUID());
                case "land" -> reply(p, "land", LandLook.answer(lands, p, r.id()));
                case "anchor" -> result(p, PlaceFiles.anchor(p, r.id()), List.of());
                case "go" -> PlaceFiles.go(p, r.id());
                case "stage" -> {
                    result(p, Stages.answer(p, r.kind(), r.id()), List.of());
                    reply(p, "list", list(p));
                }
                case "stand" -> { // the kind says how and where
                    String[] how = (r.kind() + " ").split(" ", 2);
                    result(p, NpcPlaces.put(p, ResourceLocation.parse(r.id()), how[0], how[1].strip()), List.of());
                    reply(p, "list", list(p));
                }
                case "place" -> {
                    var other = lease(p, r.id().substring(0, r.id().indexOf(':')));
                    result(p, other.isPresent() ? other.get() : PlaceFiles.save(p, r.id()), List.of());
                }
                default -> {}
            }
        } catch (RuntimeException | IOException e) {
            result(p, "mce.editor.error:" + e.getMessage(), List.of());
        }
    }

    public void onSavePart(ServerPlayer p, EditorPayloads.SavePart s) {
        if (!p.hasPermissions(2) || s.parts() < 1 || s.parts() > 480 || s.part() < 0 || s.part() >= s.parts()) return;
        Parts parts = uploads.get(p.getUUID());
        if (parts == null || parts.token() != s.token() || parts.data().length != s.parts()) {
            parts = new Parts(s.token(), new byte[s.parts()][]);
            uploads.put(p.getUUID(), parts);
        }
        parts.data()[s.part()] = s.data();
        for (byte[] d : parts.data()) if (d == null) return;
        uploads.remove(p.getUUID());
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] d : parts.data()) all.writeBytes(d);
        try {
            save(
                    p,
                    JsonParser.parseString(ScenePayloads.gunzip(all.toByteArray()))
                            .getAsJsonObject());
        } catch (RuntimeException | IOException e) {
            result(p, "mce.editor.error:" + e.getMessage(), List.of());
        }
    }

    private JsonObject list(ServerPlayer p) {
        StoryRegistry r = registry();
        JsonObject out = new JsonObject();
        String language = p.clientInformation().language();
        java.util.function.UnaryOperator<String> words = key -> textOf(r, language, key);
        out.addProperty("locale", language);
        JsonObject kinds = new JsonObject();
        TreeSet<String> namespaces = new TreeSet<>();
        for (FileKind k : KINDS) {
            JsonArray docs = new JsonArray();
            for (ResourceLocation id : new TreeSet<>(defs(r, k).keySet())) {
                namespaces.add(id.getNamespace());
                JsonObject d = new JsonObject();
                d.addProperty("id", id.toString());
                d.addProperty("workspace", Files.exists(file(p, k, id)));
                String label = k.label + " " + id;
                var issues = r.report().issues().stream()
                        .filter(i -> i.file().equals(label))
                        .filter(i -> i.severity() != dev.mce.data.validate.Severity.INFO)
                        .toList();
                long errors = issues.stream()
                        .filter(i -> i.severity() == dev.mce.data.validate.Severity.ERROR)
                        .count();
                d.addProperty("errors", errors);
                d.addProperty("notes", issues.size() - errors);
                DocNames.put(d, k, id, defs(r, k).get(id), words);
                docs.add(d);
            }
            kinds.add(k.label, docs);
        }
        out.add("kinds", kinds);
        JsonArray variables = new JsonArray();
        new java.util.TreeMap<>(r.variables()).forEach((id, v) -> variables.add(named(id.toString(), v.type().id)));
        out.add("variables", variables);
        SingleFiles.parts(out, r, (id, title) -> named(id, words.apply(title)));
        out.add("anchors", SingleFiles.anchors(p.server));
        out.add("stands", NpcPlaces.list(p.server));
        out.add("stages", Stages.list(p.server));
        out.add("sounds", SoundFiles.list(p.server));
        out.add("skins", DocNames.worn(SkinFiles.list(p.server, SkinFiles.DIR), r, words));
        out.add("pictures", SkinFiles.list(p.server, SkinFiles.PARTICLES));
        out.add("shots", SkinFiles.list(p.server, SkinFiles.PICTURES));
        out.add("builds", dev.mce.runtime.story.Builds.list(p.server));
        ModelFiles.list(p.server, out);
        JsonArray ns = new JsonArray();
        namespaces.forEach(ns::add);
        out.add("namespaces", ns);
        out.add("stories", DocNames.stories(r, words));
        return out;
    }

    /** All documents a story is made of and what leads to what. */
    private JsonObject map(ServerPlayer p) {
        StoryRegistry r = registry();
        Map<String, Map<String, JsonElement>> docs = new java.util.LinkedHashMap<>();
        JsonArray nodes = new JsonArray();
        for (String kind : StoryMap.KINDS) {
            FileKind k = kind(kind).orElseThrow();
            Map<String, JsonElement> all = new java.util.TreeMap<>();
            defs(r, k).forEach((id, def) -> {
                all.put(id.toString(), encode(k, def));
                JsonObject n = new JsonObject();
                n.addProperty("kind", kind);
                n.addProperty("id", id.toString());
                String file = k.label + " " + id;
                n.addProperty(
                        "errors",
                        r.report().issues().stream()
                                .filter(i -> i.severity() == dev.mce.data.validate.Severity.ERROR)
                                .filter(i -> i.file().equals(file))
                                .count());
                DocNames.put(
                        n, k, id, def, key -> textOf(r, p.clientInformation().language(), key));
                nodes.add(n);
            });
            docs.put(kind, all);
        }
        JsonObject out = new JsonObject();
        out.add("nodes", nodes);
        out.add(
                "stories",
                DocNames.stories(r, key -> textOf(r, p.clientInformation().language(), key)));
        out.add("links", new StoryMap(docs).json());
        return out;
    }

    private static JsonObject named(String id, String label) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("label", label);
        return o;
    }

    private JsonObject open(ServerPlayer p, FileKind k, ResourceLocation id) {
        StoryRegistry r = registry();
        Object def = defs(r, k).get(id);
        JsonObject out = new JsonObject();
        out.addProperty("kind", k.label);
        out.addProperty("id", id.toString());
        out.add("doc", def == null ? new JsonObject() : encode(k, def));
        String locale = p.clientInformation().language();
        out.addProperty("locale", locale);
        JsonObject text = new JsonObject();
        SingleFiles.collectKeys(out.get("doc"), key -> text.addProperty(key, textOf(r, locale, key)));
        String called = DocNames.key(k.label, id), name = textOf(r, locale, called);
        if (!name.isBlank()) text.addProperty(called, name);
        out.add("text", text);
        return out;
    }

    /** Takes the story for this author; what to say when somebody else edits it. */
    private Optional<String> lease(ServerPlayer p, String story) {
        return authoring
                .leases()
                .acquire(story, p.getUUID(), p.getGameProfile().getName())
                .map(l -> "mce.editor.locked:" + l.ownerName());
    }

    private void save(ServerPlayer p, JsonObject body) throws IOException {
        if (body.has("try")) {
            result(p, TryOut.begin(p, body), List.of());
            return;
        }
        if (body.has("png") || body.has("geo") || body.has("sound")) {
            var busy = lease(p, body.get("story").getAsString());
            if (busy.isPresent()) result(p, busy.get(), List.of());
            else reply(p, "result", body.has("geo") ? ModelFiles.save(p.server, body) : SkinFiles.save(p.server, body));
            return;
        }
        FileKind k = kind(body.get("kind").getAsString()).orElseThrow();
        ResourceLocation id = ResourceLocation.parse(body.get("id").getAsString());
        var other = lease(p, id.getNamespace());
        if (other.isPresent()) {
            result(p, other.get(), List.of());
            return;
        }
        Map<String, Map<String, String>> text = new HashMap<>();
        if (body.has("text")) {
            for (var e : body.getAsJsonObject("text").entrySet()) {
                Map<String, String> lines = new HashMap<>();
                String prefix = "mce.story." + id.getNamespace() + ".";
                e.getValue().getAsJsonObject().entrySet().forEach(t -> {
                    if (t.getKey().startsWith(prefix))
                        lines.put(t.getKey(), t.getValue().getAsString());
                });
                if (!lines.isEmpty() && e.getKey().matches("[a-z]{2,3}_[a-z]{2,4}")) text.put(e.getKey(), lines);
            }
        }
        JsonObject doc = new JsonObject();
        doc.addProperty("schemaVersion", JsonMigrator.CURRENT.getOrDefault(k, 1));
        body.getAsJsonObject("doc").entrySet().forEach(e -> {
            if (!e.getKey().equals("schemaVersion")) doc.add(e.getKey(), e.getValue());
        });
        List<Issue> issues = authoring.save(p.server, id, k, doc, text);
        if (k == FileKind.TRIGGER && issues.isEmpty())
            MceServices.get().triggers().written(p, id);
        result(p, issues.isEmpty() ? "mce.editor.saved:" + id : "mce.editor.invalid:" + issues.size(), issues);
    }

    private String play(ServerPlayer p, FileKind k, String what) {
        String[] at = (what + "#").split("#", -1); // a talk may name the node to begin with, a scene the moment
        ResourceLocation id = ResourceLocation.parse(at[0]);
        var s = MceServices.get();
        s.progress().once().anew(p, k.name().toLowerCase(java.util.Locale.ROOT) + " " + id); // tried once more
        switch (k) {
            case DIALOGUE -> {
                var talk = registry().dialogues().get(id);
                if (talk != null) TryOut.talk(p, talk);
                s.dialogues().start(p, id, at[1]);
            }
            case SCENE -> s.scenes().start(id, p, List.of(p), at[1].isEmpty() ? 0 : Integer.parseInt(at[1]));
            case QUEST -> {
                s.quests().reset(p, id);
                s.quests().start(p, id);
            }
            case NPC -> NpcPlaces.meet(p, id);
            case TRIGGER -> s.triggers().trial(p, id);
            case ANIMATION -> s.animations().play(p, id, false, 1);
            case NOTE -> s.notes().give(p, id, true);
            case EFFECT -> s.effects().inFront(p, id);
            case PROJECT -> {
                if (!dev.mce.runtime.command.ResetCommand.begin(p, id.getNamespace())) return "mce.editor.no_start";
            }
            default -> {}
        }
        return "mce.editor.played:" + id;
    }

    private void result(ServerPlayer p, String message, List<Issue> issues) {
        JsonObject o = new JsonObject();
        o.addProperty("message", message);
        JsonArray list = new JsonArray();
        for (Issue i : issues) {
            JsonObject j = new JsonObject();
            j.addProperty("path", i.path());
            j.addProperty("message", i.message());
            list.add(j);
        }
        o.add("issues", list);
        reply(p, "result", o);
    }

    private static void reply(ServerPlayer p, String what, JsonObject body) {
        MceNetwork.send(p, new EditorPayloads.Reply(what, ScenePayloads.gzip(body.toString())));
    }

    static Path file(ServerPlayer p, FileKind k, ResourceLocation id) {
        return AuthoringService.project(p.server, id.getNamespace()).resolve(AuthoringService.relative(id, k));
    }

    static Optional<FileKind> kind(String label) {
        return KINDS.stream().filter(k -> k.label.equals(label)).findFirst();
    }
    static Map<ResourceLocation, ?> defs(StoryRegistry r, FileKind k) {
        return switch (k) {
            case PROJECT -> SingleFiles.projects(r);
            case DIALOGUE -> r.dialogues();
            case SCENE -> r.scenes();
            case NPC -> r.npcs();
            case QUEST -> r.quests();
            case TRIGGER -> r.triggers();
            case ANIMATION -> r.animations();
            case NOTE -> r.notes();
            case EFFECT -> r.effects();
            case VARIABLES -> SingleFiles.variables(r);
            default -> Map.of();
        };
    }

    @SuppressWarnings("unchecked")
    static JsonElement encode(FileKind k, Object def) {
        Codec<Object> codec = (Codec<Object>) (Codec<?>)
                switch (k) {
                    case PROJECT -> dev.mce.data.model.ProjectDef.CODEC;
                    case DIALOGUE -> DialogueDef.CODEC;
                    case SCENE -> SceneDef.CODEC;
                    case NPC -> NpcDef.CODEC;
                    case QUEST -> QuestDef.CODEC;
                    case TRIGGER -> TriggerDef.CODEC;
                    case ANIMATION -> AnimDef.CODEC;
                    case NOTE -> NoteDef.CODEC;
                    case EFFECT -> dev.mce.data.model.EffectDef.CODEC;
                    case VARIABLES -> VariableDecl.File.CODEC;
                    default -> throw new IllegalArgumentException(k.label);
                };
        return codec.encodeStart(JsonOps.INSTANCE, def).getOrThrow();
    }

    private static String textOf(StoryRegistry r, String locale, String key) {
        String own = r.lang().getOrDefault(locale, Map.of()).get(key);
        if (own != null) return own;
        return r.lang().getOrDefault("en_us", Map.of()).getOrDefault(key, "");
    }
}
