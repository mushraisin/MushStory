package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Expr;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Characters, talks, quests, events and notes a condition names. One that is not there makes the condition silently
 * false, so it is told; only as a warning, because the rest of the story goes on as it is.
 */
record ConditionRefs(StoryRegistry reg, IssueSink.FileScope f) {
    private static String join(String path, String field) {
        return path.isEmpty() ? field : path + "." + field;
    }

    void look(Expr e, String path) {
        switch (e) {
            case Expr.All a -> all(a.args(), join(path, "all"));
            case Expr.Any a -> all(a.args(), join(path, "any"));
            case Expr.Op o -> all(o.args(), join(path, "args"));
            case Expr.Not n -> look(n.arg(), join(path, "not"));
            case Expr.QuestState q -> named(path, "id", "quest", reg.quests(), q.quest());
            case Expr.ObjectiveDone q -> named(path, "quest", "quest", reg.quests(), q.quest());
            case Expr.Knows k -> named(path, "npc", "npc", reg.npcs(), k.npc());
            case Expr.HasNote n -> named(path, "note", "note", reg.notes(), n.note());
            case Expr.Seen s -> s.npc().ifPresent(n -> named(path, "npc", "npc", reg.npcs(), n));
            case Expr.With w -> w.npc().ifPresent(n -> named(path, "npc", "npc", reg.npcs(), n));
            case Expr.Level l -> {
                String field = Expr.Level.ABOUT.get(l.of());
                if (field != null) named(path, field, l.of().equals("role_step") ? l.what().replaceFirst("/[^/]*$", "") : l.what());
            }
            case Expr.Who w -> named(path, "npc", "npc", reg.npcs(), w.npc());
            case Expr.Now n -> named(path, Expr.Now.KEYS.get(n.of()), n.what());
            case Expr.There t -> {
                if (t.of().equals("npc_at")) named(path, "npc", t.what());
            }
            default -> {}
        }
    }

    private void all(List<Expr> of, String path) {
        for (int i = 0; i < of.size(); i++) look(of.get(i), path + "[" + i + "]");
    }

    private void named(String path, String field, String id) {
        Map<ResourceLocation, ?> map =
                switch (field) {
                    case "npc" -> reg.npcs();
                    case "event" -> reg.triggers();
                    case "realm" -> reg.realms();
                    case "role" -> reg.roles();
                    case "folk" -> reg.folks();
                    case "dialogue" -> reg.dialogues();
                    default -> null;
                };
        ResourceLocation at = map == null ? null : ResourceLocation.tryParse(id);
        if (at != null) named(path, field, field, map, at);
    }

    /** What the mod brings may be missing when only a story is looked at. */
    private void named(String path, String field, String what, Map<ResourceLocation, ?> map, ResourceLocation id) {
        if (!id.getNamespace().equals("mce") && !map.containsKey(id))
            f.warn(join(path, field), "dangling_ref", "unknown " + what + " " + id + ": this is never so");
    }
}
