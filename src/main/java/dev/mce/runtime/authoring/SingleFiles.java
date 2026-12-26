package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.VariableDecl;
import dev.mce.runtime.story.StoryTold;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/** What a story has one file of: its variables, and the start with chapters and endings (D54). */
final class SingleFiles {
    private SingleFiles() {}

    /** Named by their file, {@code <story>:project}, as every document of the editor is. */
    static Map<ResourceLocation, ProjectDef> projects(StoryRegistry r) {
        Map<ResourceLocation, ProjectDef> out = new HashMap<>();
        r.projects().forEach((id, p) -> out.put(id.withPath("project"), p));
        return out;
    }

    /** Variables are one file per story, {@code <story>:variables}. */
    static Map<ResourceLocation, VariableDecl.File> variables(StoryRegistry r) {
        Map<ResourceLocation, List<VariableDecl>> byFile = new HashMap<>();
        new TreeMap<>(r.variables())
                .values()
                .forEach(v -> byFile.computeIfAbsent(v.id().withPath("variables"), k -> new ArrayList<>())
                        .add(v));
        Map<ResourceLocation, VariableDecl.File> out = new HashMap<>();
        byFile.forEach((id, list) -> out.put(id, new VariableDecl.File(List.copyOf(list))));
        return out;
    }

    /** Adds a variable of the player to the story of its name; returns what to tell the author. */
    static String declare(
            AuthoringService authoring, MinecraftServer server, StoryRegistry r, ResourceLocation id, String type)
            throws IOException {
        if (r.variables().containsKey(id)) return "mce.editor.declared:" + id;
        ResourceLocation file = id.withPath("variables");
        VariableDecl.File old = variables(r).get(file);
        JsonObject doc = old == null
                ? new JsonObject()
                : EditorService.encode(FileKind.VARIABLES, old).getAsJsonObject();
        doc.addProperty("schemaVersion", JsonMigrator.CURRENT.getOrDefault(FileKind.VARIABLES, 1));
        if (!doc.has("variables")) doc.add("variables", new JsonArray());
        doc.getAsJsonArray("variables").add(variable(id, type));
        var issues = authoring.save(server, file, FileKind.VARIABLES, doc);
        return issues.isEmpty()
                ? "mce.editor.declared:" + id
                : "mce.editor.error:" + issues.get(0).message();
    }

    static JsonObject variable(ResourceLocation id, String type) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id.toString());
        o.addProperty("type", type);
        o.addProperty("scope", "player");
        switch (type) {
            case "bool" -> {
                o.addProperty("default", false);
                o.addProperty("flag", true);
            }
            case "string" -> o.addProperty("default", "");
            default -> o.addProperty("default", 0);
        }
        return o;
    }

    /** The places set in this world. */
    static JsonArray anchors(MinecraftServer server) {
        JsonArray out = new JsonArray();
        dev.mce.runtime.scene.AnchorStore.get(server).all().forEach((name, a) -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", name);
            o.addProperty("label", dev.mce.runtime.stage.Stages.label(server, name));
            o.addProperty("in", a.dimension().location().toString());
            o.addProperty("x", a.x());
            o.addProperty("y", a.y());
            o.addProperty("z", a.z());
            o.addProperty("yaw", a.yaw());
            out.add(o);
        });
        return out;
    }

    /** Chapters, endings and goals of all stories, for the lists of the editor. */
    static void parts(JsonObject to, StoryRegistry r, BiFunction<String, String, JsonObject> named) {
        JsonArray chapters = new JsonArray(), endings = new JsonArray(), goals = new JsonArray();
        for (var p : new TreeMap<>(r.projects()).values()) {
            String ns = p.id().getNamespace() + ":";
            p.chapters().forEach(c -> chapters.add(named.apply(ns + c.id(), c.title())));
            p.endings().forEach(e -> endings.add(named.apply(ns + e.id(), e.title())));
        }
        r.quests()
                .forEach((id, q) -> q.objectives()
                        .forEach(g -> goals.add(
                                named.apply(id + "#" + g.info().id(), g.info().text()))));
        to.add("chapters", chapters);
        to.add("endings", endings);
        to.add("objectives", goals);
        JsonArray ties = new JsonArray();
        r.npcs().forEach((id, n) -> n.ties().steps().stream()
                .sorted(java.util.Comparator.comparingDouble(dev.mce.data.model.Ties.Step::from))
                .forEach(s -> ties.add(named.apply(id + "#" + Math.round(s.from()), s.name()))));
        to.add("ties", ties);
        JsonArray answers = new JsonArray(), signals = new JsonArray();
        new TreeMap<>(r.dialogues()).values().forEach(d -> d.nodes().forEach(n -> {
            if (n instanceof DialogueNode.Choice c)
                c.options().forEach(o -> answers.add(named.apply(StoryTold.answer(o.words()), o.words())));
        }));
        r.triggers().values().stream()
                .filter(t -> t.when() == Enums.TriggerWhen.SIGNAL)
                .flatMap(t -> t.of().stream())
                .distinct()
                .sorted()
                .forEach(s -> signals.add(named.apply(s, "")));
        to.add("answers", answers);
        to.add("signals", signals);
    }

    /** Every string in the document that is a story text key. */
    static void collectKeys(JsonElement e, java.util.function.Consumer<String> out) {
        if (e.isJsonObject()) {
            e.getAsJsonObject().entrySet().forEach(x -> collectKeys(x.getValue(), out));
        } else if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> collectKeys(x, out));
        } else if (e.isJsonPrimitive()
                && e.getAsJsonPrimitive().isString()
                && e.getAsString().startsWith("mce.story.")) {
            out.accept(e.getAsString());
        }
    }
}
