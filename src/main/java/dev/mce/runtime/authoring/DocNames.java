package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.ExprCodec;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import dev.mce.data.model.NoteDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.scene.AnchorStore;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** What a document is called in the editor (D137): as the author named it, else by what is in it. */
final class DocNames {
    private DocNames() {}

    /** The text that keeps the name the author gave. */
    static String key(String kind, ResourceLocation id) {
        return "mce.story." + id.getNamespace() + ".called." + kind + "."
                + id.getPath().replace('/', '.');
    }

    /** @param text the words of a key, empty when there are none */
    static void put(JsonObject to, FileKind kind, ResourceLocation id, Object def, UnaryOperator<String> text) {
        String own = switch (def) {
            case NpcDef n -> text.apply(n.name());
            case QuestDef q -> text.apply(q.title());
            case ProjectDef x -> text.apply(x.title());
            case NoteDef n -> text.apply(n.title());
            case dev.mce.data.model.RealmDef r -> text.apply(r.name());
            case dev.mce.data.model.RoleDef r -> r.name().map(text).orElseGet(() -> r.hero().equals("me") ? "" : text.apply(
                    dev.mce.MceServices.get().npcs().name(ResourceLocation.parse(r.hero())).orElse("")));
            case dev.mce.data.model.FolkDef r -> text.apply(r.name());
            case dev.mce.data.model.PanelDef r -> r.name().map(text).orElse("");
            default -> text.apply(key(kind.label, id));
        };
        if (!own.isBlank()) to.addProperty("label", own);
        else if (def instanceof DialogueDef d) says(d, text, to);
        else if (def instanceof TriggerDef t) to.add("event", event(t));
    }

    /** A skin is called like who wears it. */
    static JsonArray worn(JsonArray skins, StoryRegistry r, UnaryOperator<String> text) {
        Map<String, Set<String>> who = new HashMap<>();
        for (NpcDef n : r.npcs().values())
            if (n.model() instanceof NpcDef.PlayerModel m && m.skin().isPresent()) {
                String name = text.apply(n.name());
                if (!name.isBlank())
                    who.computeIfAbsent(m.skin().get().toString(), k -> new TreeSet<>())
                            .add(name);
            }
        for (JsonElement e : skins) {
            Set<String> names = who.get(e.getAsJsonObject().get("id").getAsString());
            if (names != null) e.getAsJsonObject().addProperty("label", String.join(", ", names));
        }
        return skins;
    }

    /** What each story is called: by the title of its beginning, else as the author named it. */
    static JsonObject stories(StoryRegistry r, UnaryOperator<String> text) {
        JsonObject out = new JsonObject();
        for (FileKind k : EditorService.KINDS)
            for (ResourceLocation id : EditorService.defs(r, k).keySet()) {
                String own = text.apply("mce.story." + id.getNamespace() + ".called.story");
                if (!own.isBlank()) out.addProperty(id.getNamespace(), own);
            }
        EditorService.defs(r, FileKind.PROJECT).forEach((id, def) -> {
            String title = text.apply(((ProjectDef) def).title());
            if (!title.isBlank()) out.addProperty(id.getNamespace(), title);
        });
        return out;
    }

    /** The first line of a talk. */
    private static void says(DialogueDef d, UnaryOperator<String> text, JsonObject to) {
        for (DialogueNode n : d.nodes())
            if (n instanceof DialogueNode.Line l && !text.apply(l.text()).isBlank()) {
                to.addProperty("says", text.apply(l.text()));
                return;
            }
    }

    /** The client says it in the language of the author. */
    private static JsonObject event(TriggerDef t) {
        JsonObject o = new JsonObject();
        o.addProperty("when", t.when().id);
        t.does().ifPresent(d -> o.addProperty("does", d.id));
        t.of().ifPresent(of -> o.addProperty("of", of));
        t.anchor().ifPresent(a -> o.addProperty("anchor", a));
        block(t).ifPresent(b -> o.addProperty("block", b));
        o.addProperty("hour", t.hour());
        o.addProperty("count", t.count());
        if (t.when() == Enums.TriggerWhen.FACT)
            t.require()
                    .flatMap(e -> ExprCodec.CODEC.encodeStart(JsonOps.INSTANCE, e).result())
                    .ifPresent(e -> o.add("require", e));
        return o;
    }

    /** The block a click is waited for, if that part of the world is there now. */
    private static Optional<String> block(TriggerDef t) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || t.when() != Enums.TriggerWhen.USE) return Optional.empty();
        if (!(t.shape().orElse(null) instanceof TriggerDef.Box b)) return Optional.empty();
        return t.anchor().flatMap(AnchorStore.get(server)::find).flatMap(a -> {
            V3 m = a.frame().toWorld(new V3(
                    (b.min().x() + b.max().x()) / 2,
                    (b.min().y() + b.max().y()) / 2,
                    (b.min().z() + b.max().z()) / 2));
            BlockPos at = BlockPos.containing(m.x(), m.y(), m.z());
            var level = server.getLevel(a.dimension());
            if (level == null || !level.isLoaded(at) || level.getBlockState(at).isAir()) return Optional.empty();
            return Optional.of(BuiltInRegistries.BLOCK
                    .getKey(level.getBlockState(at).getBlock())
                    .toString());
        });
    }
}
