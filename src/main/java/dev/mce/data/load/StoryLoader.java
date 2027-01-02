package dev.mce.data.load;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.codec.ErrorPaths;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.NoteDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.RealmDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.VariableDecl;
import dev.mce.data.validate.IssueSink;
import dev.mce.data.validate.KnownIds;
import dev.mce.data.validate.StoryValidator;
import dev.mce.data.validate.ValidationReport;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Raw files → migrated → decoded → validated {@link StoryRegistry}. A file that fails to parse,
 * migrate or decode is left out entirely (never half-loaded); cross-reference problems are
 * reported but do not remove files, because the runtime skips bad nodes on its own (pillar 6).
 */
public final class StoryLoader {
    private static final Codec<Map<String, String>> LANG = Codec.unboundedMap(Codec.STRING, Codec.STRING);

    private final JsonMigrator migrator;
    private final KnownIds known;

    public StoryLoader(JsonMigrator migrator, KnownIds known) {
        this.migrator = migrator;
        this.known = known;
    }

    public StoryRegistry load(List<RawFile> files, int revision) {
        long start = System.nanoTime();
        IssueSink sink = new IssueSink();
        Map<String, RawFile> unique = dedupe(files, sink);

        Map<ResourceLocation, ProjectDef> projects = new HashMap<>();
        Map<ResourceLocation, VariableDecl> variables = new LinkedHashMap<>();
        Map<ResourceLocation, DialogueDef> dialogues = new HashMap<>();
        Map<ResourceLocation, SceneDef> scenes = new HashMap<>();
        Map<ResourceLocation, NpcDef> npcs = new HashMap<>();
        Map<ResourceLocation, QuestDef> quests = new HashMap<>();
        Map<ResourceLocation, TriggerDef> triggers = new HashMap<>();
        Map<ResourceLocation, AnimDef> animations = new HashMap<>();
        Map<ResourceLocation, NoteDef> notes = new HashMap<>();
        Map<ResourceLocation, RealmDef> realms = new HashMap<>();
        Map<ResourceLocation, dev.mce.data.model.RoleDef> roles = new HashMap<>();
        Map<ResourceLocation, dev.mce.data.model.FolkDef> folks = new HashMap<>();
        Map<ResourceLocation, dev.mce.data.model.PanelDef> panels = new HashMap<>();
        Map<ResourceLocation, EffectDef> effects = new HashMap<>();
        Map<String, Map<String, String>> lang = new HashMap<>();

        Swaps swaps = new Swaps(unique.values(), known);
        for (RawFile file : unique.values()) {
            IssueSink.FileScope scope = sink.file(file.display());
            if (file.parseError().isPresent()) {
                scope.error("", "decode", file.parseError().get() + " (" + file.source() + ")");
                continue;
            }
            JsonElement json = swaps.in(file, file.json().orElseThrow());
            switch (file.kind()) {
                case LANG -> decode(file, json, LANG, scope).ifPresent(m -> mergeLang(file, m, lang, scope));
                case PROJECT ->
                    decodeVersioned(file, json, ProjectDef.CODEC, scope, false).ifPresent(p -> projects.put(p.id(), p));
                case VARIABLES ->
                    decodeVersioned(file, json, VariableDecl.File.CODEC, scope, true)
                            .ifPresent(f -> mergeVariables(f, variables, scope));
                case DIALOGUE ->
                    decodeVersioned(file, json, DialogueDef.CODEC, scope, true)
                            .ifPresent(d -> dialogues.put(file.id(), d));
                case SCENE ->
                    decodeVersioned(file, json, SceneDef.CODEC, scope, true).ifPresent(s -> scenes.put(file.id(), s));
                case NPC ->
                    decodeVersioned(file, json, NpcDef.CODEC, scope, true).ifPresent(n -> npcs.put(file.id(), n));
                case QUEST ->
                    decodeVersioned(file, json, QuestDef.CODEC, scope, true).ifPresent(q -> quests.put(file.id(), q));
                case ANIMATION ->
                    decodeVersioned(file, json, AnimDef.CODEC, scope, true)
                            .ifPresent(a -> animations.put(file.id(), a));
                case NOTE ->
                    decodeVersioned(file, json, NoteDef.CODEC, scope, true).ifPresent(n -> notes.put(file.id(), n));
                case REALM ->
                    decodeVersioned(file, json, RealmDef.CODEC, scope, true).ifPresent(r -> realms.put(file.id(), r));
                case ROLE ->
                    decodeVersioned(file, json, dev.mce.data.model.RoleDef.CODEC, scope, true).ifPresent(r -> roles.put(file.id(), r));
                case FOLK ->
                    decodeVersioned(file, json, dev.mce.data.model.FolkDef.CODEC, scope, true).ifPresent(r -> folks.put(file.id(), r));
                case PANEL ->
                    decodeVersioned(file, json, dev.mce.data.model.PanelDef.CODEC, scope, true).ifPresent(r -> panels.put(file.id(), r));
                case EFFECT ->
                    decodeVersioned(file, json, EffectDef.CODEC, scope, true).ifPresent(e -> effects.put(file.id(), e));
                case TRIGGER ->
                    decodeVersioned(file, json, TriggerDef.CODEC, scope, true)
                            .ifPresent(t -> triggers.put(file.id(), t));
            }
        }

        StoryRegistry draft = new StoryRegistry(
                projects,
                variables,
                dialogues,
                scenes,
                npcs,
                quests,
                triggers,
                animations,
                notes,
                realms,
                roles,
                folks,
                panels,
                effects,
                lang,
                ValidationReport.EMPTY,
                revision);
        new StoryValidator(draft, sink, known).run();
        long millis = (System.nanoTime() - start) / 1_000_000;
        ValidationReport report = new ValidationReport(sink.issues(), unique.size(), millis);
        return new StoryRegistry(
                projects,
                variables,
                dialogues,
                scenes,
                npcs,
                quests,
                triggers,
                animations,
                notes,
                realms,
                roles,
                folks,
                panels,
                effects,
                lang,
                report,
                revision);
    }

    /** Same kind + id from two sources: the later origin (workspace) wins, as D4 makes it the working copy. */
    private static Map<String, RawFile> dedupe(List<RawFile> files, IssueSink sink) {
        Map<String, RawFile> out = new LinkedHashMap<>();
        for (RawFile f : files) {
            String key = f.kind() + "|" + f.id();
            RawFile old = out.get(key);
            if (old == null) {
                out.put(key, f);
            } else if (f.origin().ordinal() > old.origin().ordinal()) {
                sink.file(f.display()).info("", "override", f.source() + " overrides " + old.source());
                out.put(key, f);
            } else {
                sink.file(f.display())
                        .error("", "duplicate_id", "defined in both " + old.source() + " and " + f.source());
            }
        }
        return out;
    }

    private <A> java.util.Optional<A> decodeVersioned(
            RawFile file, JsonElement json, Codec<A> codec, IssueSink.FileScope scope, boolean idFromPath) {
        if (!json.isJsonObject()) {
            scope.error("", "decode", "expected a JSON object");
            return java.util.Optional.empty();
        }
        DataResult<JsonMigrator.Migrated> migrated = migrator.migrate(file.kind(), json.getAsJsonObject());
        if (migrated.isError()) {
            scope.error(
                    "schemaVersion", "schema", migrated.error().orElseThrow().message());
            return java.util.Optional.empty();
        }
        JsonMigrator.Migrated m = migrated.getOrThrow();
        if (!m.applied().isEmpty()) {
            scope.info(
                    "",
                    "migrated",
                    "migrated from v" + m.fromVersion() + " to v" + migrator.currentVersion(file.kind()));
        }
        JsonObject body = m.json();
        body.remove("schemaVersion");
        if (idFromPath && body.has("id")) {
            JsonElement declared = body.remove("id");
            if (!declared.isJsonPrimitive()
                    || !declared.getAsString().equals(file.id().toString())) {
                scope.error("id", "id_mismatch", "id " + declared + " does not match file path id " + file.id());
            }
        }
        return decode(file, body, codec, scope);
    }

    private static <A> java.util.Optional<A> decode(
            RawFile file, JsonElement json, Codec<A> codec, IssueSink.FileScope scope) {
        DataResult<A> r = codec.parse(JsonOps.INSTANCE, json);
        r.error().ifPresent(e -> {
            for (ErrorPaths.Entry entry : ErrorPaths.parse(e.message())) {
                scope.error(entry.path(), "decode", entry.message());
            }
        });
        return r.result();
    }

    private static void mergeVariables(
            VariableDecl.File f, Map<ResourceLocation, VariableDecl> into, IssueSink.FileScope scope) {
        for (int i = 0; i < f.variables().size(); i++) {
            VariableDecl d = f.variables().get(i);
            if (into.putIfAbsent(d.id(), d) != null) {
                scope.error("variables[" + i + "].id", "duplicate_id", "variable " + d.id() + " is declared twice");
            }
        }
    }

    private static void mergeLang(
            RawFile file,
            Map<String, String> entries,
            Map<String, Map<String, String>> into,
            IssueSink.FileScope scope) {
        String locale = file.id().getPath();
        Map<String, String> table = into.computeIfAbsent(locale, k -> new HashMap<>());
        entries.forEach((k, v) -> {
            String old = table.putIfAbsent(k, v);
            if (old != null && !old.equals(v))
                scope.warn(k, "duplicate_id", "key defined in two namespaces with different text");
        });
    }
}
