package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.stage.Stages;
import java.nio.file.Files;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** What the editor is told at once: the lists to choose from, and the map of the story. */
final class EditorLists {
    private EditorLists() {}

    /** Everything the editor can name: documents, values, places, files. */
    static JsonObject list(ServerPlayer p) {
        StoryRegistry r = EditorService.registry();
        JsonObject out = new JsonObject();
        String language = p.clientInformation().language();
        java.util.function.UnaryOperator<String> words = key -> EditorService.textOf(r, language, key);
        out.addProperty("locale", language);
        JsonObject kinds = new JsonObject();
        TreeSet<String> namespaces = new TreeSet<>();
        for (FileKind k : EditorService.KINDS) {
            JsonArray docs = new JsonArray();
            for (ResourceLocation id : new TreeSet<>(EditorService.defs(r, k).keySet())) {
                namespaces.add(id.getNamespace());
                JsonObject d = new JsonObject();
                d.addProperty("id", id.toString());
                d.addProperty("workspace", Files.exists(EditorService.file(p, k, id)));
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
                DocNames.put(d, k, id, EditorService.defs(r, k).get(id), words);
                docs.add(d);
            }
            kinds.add(k.label, docs);
        }
        out.add("kinds", kinds);
        JsonArray variables = new JsonArray();
        new java.util.TreeMap<>(r.variables()).forEach((id, v) -> variables.add(named(id.toString(), v.type().id)));
        out.add("variables", variables);
        SingleFiles.parts(out, r, (id, title) -> named(id, words.apply(title)), dev.mce.runtime.scene.Movers.names(p.server));
        JsonObject folks = new JsonObject(); // who belongs to whom
        r.folks().forEach((id, f) -> {
            JsonArray members = new JsonArray();
            f.members().forEach(m -> members.add(m.toString()));
            folks.add(id.toString(), members);
        });
        out.add("folks", folks);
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
    static JsonObject map(ServerPlayer p) {
        StoryRegistry r = EditorService.registry();
        Map<String, Map<String, JsonElement>> docs = new java.util.LinkedHashMap<>();
        JsonArray nodes = new JsonArray();
        for (String kind : StoryMap.KINDS) {
            FileKind k = EditorService.kind(kind).orElseThrow();
            Map<String, JsonElement> all = new java.util.TreeMap<>();
            EditorService.defs(r, k).forEach((id, def) -> {
                all.put(id.toString(), EditorService.encode(k, def));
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
                if (def instanceof dev.mce.data.model.PanelDef d && (d.always() || d.key().isPresent())) n.addProperty("alone", true);
                DocNames.put(
                        n, k, id, def, key -> EditorService.textOf(r, p.clientInformation().language(), key));
                nodes.add(n);
            });
            docs.put(kind, all);
        }
        JsonObject out = new JsonObject();
        out.add("nodes", nodes);
        out.add(
                "stories",
                DocNames.stories(r, key -> EditorService.textOf(r, p.clientInformation().language(), key)));
        out.add("links", new StoryMap(docs).json());
        return out;
    }

    private static JsonObject named(String id, String label) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("label", label);
        return o;
    }
}
