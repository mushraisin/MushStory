package dev.mce.data.pack;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Writes the story of one namespace back to pack files in canonical form (defaults omitted,
 * {@code schemaVersion} first, sorted lang keys). Used to fork a loaded story into the world
 * workspace and by the editor to save documents (D14).
 */
public final class StoryWriter {
    private StoryWriter() {}

    public static Map<String, byte[]> write(StoryRegistry r, String ns) {
        Map<String, byte[]> out = new TreeMap<>();
        String base = "data/" + ns + "/mce/";
        r.projects().values().stream()
                .filter(p -> p.id().getNamespace().equals(ns))
                .findFirst()
                .ifPresent(p -> out.put(base + "project.json", file(FileKind.PROJECT, ProjectDef.CODEC, p)));
        List<VariableDecl> vars = r.variables().values().stream()
                .filter(v -> v.id().getNamespace().equals(ns))
                .sorted(java.util.Comparator.comparing(v -> v.id().toString()))
                .toList();
        if (!vars.isEmpty()) {
            out.put(
                    base + "variables.json",
                    file(FileKind.VARIABLES, VariableDecl.File.CODEC, new VariableDecl.File(vars)));
        }
        each(out, base, "dialogues/", ns, r.dialogues(), FileKind.DIALOGUE, DialogueDef.CODEC);
        each(out, base, "scenes/", ns, r.scenes(), FileKind.SCENE, SceneDef.CODEC);
        each(out, base, "npcs/", ns, r.npcs(), FileKind.NPC, NpcDef.CODEC);
        each(out, base, "quests/", ns, r.quests(), FileKind.QUEST, QuestDef.CODEC);
        each(out, base, "triggers/", ns, r.triggers(), FileKind.TRIGGER, TriggerDef.CODEC);
        each(out, base, "animations/", ns, r.animations(), FileKind.ANIMATION, AnimDef.CODEC);
        each(out, base, "effects/", ns, r.effects(), FileKind.EFFECT, EffectDef.CODEC);
        each(out, base, "notes/", ns, r.notes(), FileKind.NOTE, NoteDef.CODEC);
        each(out, base, "realms/", ns, r.realms(), FileKind.REALM, RealmDef.CODEC);
        each(out, base, "roles/", ns, r.roles(), FileKind.ROLE, dev.mce.data.model.RoleDef.CODEC);
        each(out, base, "folks/", ns, r.folks(), FileKind.FOLK, dev.mce.data.model.FolkDef.CODEC);
        each(out, base, "panels/", ns, r.panels(), FileKind.PANEL, dev.mce.data.model.PanelDef.CODEC);
        String prefix = "mce.story." + ns + ".";
        r.lang().forEach((locale, table) -> {
            JsonObject o = new JsonObject();
            new TreeMap<>(table).forEach((k, v) -> {
                if (k.startsWith(prefix)) o.addProperty(k, v);
            });
            if (o.size() > 0) out.put(base + "lang/" + locale + ".json", bytes(o));
        });
        return out;
    }

    /** One document as canonical JSON bytes. */
    public static <T> byte[] file(FileKind kind, Codec<T> codec, T value) {
        JsonElement body = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
        JsonObject o = new JsonObject();
        o.addProperty("schemaVersion", JsonMigrator.CURRENT.getOrDefault(kind, 1));
        body.getAsJsonObject().entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
        return bytes(o);
    }

    private static <T> void each(
            Map<String, byte[]> out,
            String base,
            String folder,
            String ns,
            Map<ResourceLocation, T> defs,
            FileKind kind,
            Codec<T> codec) {
        defs.forEach((id, def) -> {
            if (id.getNamespace().equals(ns)) out.put(base + folder + id.getPath() + ".json", file(kind, codec, def));
        });
    }

    private static byte[] bytes(JsonElement json) {
        return (new GsonBuilder()
                                .setPrettyPrinting()
                                .disableHtmlEscaping()
                                .create()
                                .toJson(json) + "\n")
                .getBytes(StandardCharsets.UTF_8);
    }
}
