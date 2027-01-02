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
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
            FileKind.REALM,
            FileKind.ROLE,
            FileKind.FOLK,
            FileKind.PANEL,
            FileKind.SCENE,
            FileKind.ANIMATION,
            FileKind.EFFECT,
            FileKind.TRIGGER,
            FileKind.VARIABLES);

    private final AuthoringService authoring;
    private final Map<UUID, Parts> uploads = new HashMap<>();
    private final Map<UUID, LandLook> lands = new HashMap<>();

    private record Parts(int token, byte[][] data) {}

    public EditorService(AuthoringService authoring) {
        this.authoring = authoring;
    }

    static StoryRegistry registry() {
        return MceServices.get().stories().current();
    }

    public void onRequest(ServerPlayer p, EditorPayloads.Request r) {
        if (!p.hasPermissions(2)) return;
        try {
            switch (r.action()) {
                case "list" -> reply(p, "list", EditorLists.list(p));
                case "open" ->
                    kind(r.kind()).ifPresent(k -> reply(p, "doc", open(p, k, ResourceLocation.parse(r.id()))));
                case "map" -> reply(p, "map", EditorLists.map(p));
                case "uses" -> {
                    String locale = p.clientInformation().language();
                    reply(p, "uses", Removal.uses(p, r.kind(), r.id(), key -> textOf(registry(), locale, key)));
                }
                case "delete", "undelete" -> {
                    var other = lease(p, r.id().split(":")[0]);
                    result(p, other.isPresent() ? other.get() : Removal.answer(p, r), List.of());
                    reply(p, "list", EditorLists.list(p));
                }
                case "play" -> kind(r.kind()).ifPresent(k -> result(p, play(p, k, r.id()), List.of()));
                case "declare" -> { // the kind is the type of the variable
                    ResourceLocation id = ResourceLocation.parse(r.id());
                    var other = lease(p, id.getNamespace());
                    String said = other.isPresent()
                            ? other.get()
                            : SingleFiles.declare(authoring, p.server, registry(), id, r.kind());
                    result(p, said, List.of());
                    reply(p, "list", EditorLists.list(p));
                }
                case "state" -> reply(p, "state", StoryState.answer(p, r.kind(), r.id()));
                case "untry" -> TryOut.end(p);
                case "packs" -> reply(p, "packs", PackFiles.answer(authoring, p, r.kind(), r.id()));
                case "close" -> authoring.leases().release(r.id(), p.getUUID());
                case "land" -> reply(p, "land", LandLook.answer(lands, p, r.id()));
                case "anchor" -> result(p, PlaceFiles.anchor(p, r.id(), r.kind()), List.of());
                case "build" -> reply(p, "build", BuildLook.answer(p, r.id()));
                case "build_turn" -> {
                    result(p, BuildLook.turn(p, r.id()), List.of());
                    reply(p, "build", BuildLook.answer(p, r.id()));
                }
                case "blocks" -> result(p, RecipeBlocks.put(p, r.id(), r.kind()), List.of());
                case "people" -> {
                    result(p, RecipeBlocks.people(p, r.id(), r.kind()), List.of());
                    reply(p, "list", EditorLists.list(p));
                }
                case "go" -> PlaceFiles.go(p, r.id());
                case "stage" -> {
                    result(p, Stages.answer(p, r.kind(), r.id()), List.of());
                    reply(p, "list", EditorLists.list(p));
                }
                case "gate" -> {
                    result(p, dev.mce.runtime.stage.GateEntity.answer(p, r.kind(), r.id()), List.of());
                    reply(p, "list", EditorLists.list(p));
                }
                case "light" -> result(p, dev.mce.runtime.stage.LightEntity.answer(p, r.kind(), r.id()), List.of());
                case "stand" -> { // the kind says how and where
                    String[] how = (r.kind() + " ").split(" ", 2);
                    result(p, NpcPlaces.put(p, ResourceLocation.parse(r.id()), how[0], how[1].strip()), List.of());
                    reply(p, "list", EditorLists.list(p));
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
        List<AuthoringService.Doc> docs = new java.util.ArrayList<>();
        docs.add(new AuthoringService.Doc(id, k, versioned(k, body.getAsJsonObject("doc"))));
        if (body.get("more") instanceof JsonArray more) // a ready recipe: all of it at once
            for (var e : more) {
                JsonObject o = e.getAsJsonObject();
                FileKind of = kind(o.get("kind").getAsString()).orElseThrow();
                ResourceLocation its = ResourceLocation.parse(o.get("id").getAsString());
                if (!its.getNamespace().equals(id.getNamespace())) throw new IOException("another story: " + its);
                docs.add(new AuthoringService.Doc(its, of, versioned(of, o.getAsJsonObject("doc"))));
            }
        List<Issue> issues = authoring.save(p.server, id.getNamespace(), docs, text);
        if (issues.isEmpty())
            for (var d : docs) if (d.kind() == FileKind.TRIGGER) MceServices.get().triggers().written(p, d.id());
        result(p, issues.isEmpty() ? "mce.editor.saved:" + id : "mce.editor.invalid:" + issues.size(), issues);
    }

    private static JsonObject versioned(FileKind k, JsonObject from) {
        JsonObject doc = new JsonObject();
        doc.addProperty("schemaVersion", JsonMigrator.CURRENT.getOrDefault(k, 1));
        from.entrySet().forEach(e -> {
            if (!e.getKey().equals("schemaVersion")) doc.add(e.getKey(), e.getValue());
        });
        return doc;
    }

    private String play(ServerPlayer p, FileKind k, String what) {
        String[] at = (what + "#").split("#", -1); // a talk may name the node to begin with, a scene the moment
        ResourceLocation id = ResourceLocation.parse(at[0]);
        var s = MceServices.get();
        s.progress().once().anew(p, k.name().toLowerCase(java.util.Locale.ROOT) + " " + id); // tried once more
        s.progress().clothes().asBefore(p, id.getNamespace()); // everybody begins as they usually look
        switch (k) {
            case DIALOGUE -> {
                var talk = registry().dialogues().get(id);
                if (talk != null) TryOut.talk(p, s.dialogues().them.tried(p, registry(), id, talk));
                s.dialogues().start(p, id, at[1]);
                s.dialogues().turns.voice(p.getUUID()); // to hear it, nobody has to be looked for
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
            case REALM -> s.progress().own(p, new dev.mce.data.model.Crossing.Realm(id, dev.mce.data.model.Crossing.How.GO, false), "try " + id);
            case ROLE -> s.progress().own(p, new dev.mce.data.model.Roles.Look(List.of(), Optional.of(id)), "try " + id);
            case FOLK -> s.progress().folks().show(p, id);
            case PANEL -> s.progress().own(p, new dev.mce.data.model.Paneled.Panel(id, true), "try " + id);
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
            case REALM -> r.realms();
            case ROLE -> r.roles();
            case FOLK -> r.folks();
            case PANEL -> r.panels();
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
                    case REALM -> dev.mce.data.model.RealmDef.CODEC;
                    case ROLE -> dev.mce.data.model.RoleDef.CODEC;
                    case FOLK -> dev.mce.data.model.FolkDef.CODEC;
                    case PANEL -> dev.mce.data.model.PanelDef.CODEC;
                    case EFFECT -> dev.mce.data.model.EffectDef.CODEC;
                    case VARIABLES -> VariableDecl.File.CODEC;
                    default -> throw new IllegalArgumentException(k.label);
                };
        JsonElement encoded = codec.encodeStart(JsonOps.INSTANCE, def).getOrThrow();
        if (k == FileKind.NPC && def instanceof NpcDef npc && encoded instanceof JsonObject json)
            // the default is left out by the codec, but the author has to see and be able to change it
            json.addProperty("invulnerable", npc.invulnerable());
        return encoded;
    }

    static String textOf(StoryRegistry r, String locale, String key) {
        String own = r.lang().getOrDefault(locale, Map.of()).get(key);
        if (own != null) return own;
        return r.lang().getOrDefault("en_us", Map.of()).getOrDefault(key, "");
    }
}
