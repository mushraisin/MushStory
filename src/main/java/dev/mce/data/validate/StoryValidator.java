package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.ExprType;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Hour;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.RealmDef;
import dev.mce.data.model.Senses;
import dev.mce.data.model.StoryRef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.VariableDecl;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Cross-file validation over a decoded registry. Adds issues; never removes data. */
public final class StoryValidator {
    private final StoryRegistry reg;
    private final IssueSink sink;
    private final Checks c;
    private final KnownIds known;

    public StoryValidator(StoryRegistry reg, IssueSink sink, KnownIds known) {
        this.reg = reg;
        this.sink = sink;
        this.known = known;
        this.c = new Checks(reg, known);
    }

    public void run() {
        Map<String, Set<String>> curves = new HashMap<>();
        reg.projects().forEach((id, p) -> {
            curves.computeIfAbsent(id.getNamespace(), k -> new HashSet<>())
                    .addAll(p.curves().keySet());
            project(id, p);
        });
        reg.variables().values().forEach(this::variable);
        c.them = true;
        reg.dialogues().forEach((id, d) -> new DialogueValidator(c, sink.file("dialogue " + id), id, d).run());
        c.them = false;
        reg.scenes()
                .forEach((id, s) -> new SceneValidator(
                                c, sink.file("scene " + id), id, s, curves.getOrDefault(id.getNamespace(), Set.of()))
                        .run());
        reg.npcs().forEach(this::npc);
        reg.quests().forEach(this::quest);
        reg.triggers().forEach(this::trigger);
        reg.notes().forEach((id, n) -> {
            IssueSink.FileScope f = sink.file("note " + id);
            c.key(f, id.getNamespace(), "title", n.title());
            for (int i = 0; i < n.pages().size(); i++)
                c.key(f, id.getNamespace(), "pages[" + i + "]", n.pages().get(i));
            n.from().ifPresent(k -> c.key(f, id.getNamespace(), "from", k));
        });
        reg.realms().forEach(this::realm);
        reg.roles().forEach((id, r) -> RoleChecks.look(c, reg, sink.file("role " + id), id, r));
        reg.folks().forEach((id, r) -> FolkChecks.look(c, reg, sink.file("folk " + id), id, r));
        reg.panels().forEach((id, d) -> PanelChecks.of(c, sink.file("panel " + id), id.getNamespace(), d, reg));
        reg.animations().forEach((id, a) -> AnimChecks.file(c, sink.file("animation " + id), a, known));
        new LangValidator(reg, sink, c.keys, defaultLocales()).run();
    }

    private void project(ResourceLocation id, ProjectDef p) {
        IssueSink.FileScope f = sink.file("project " + id.getNamespace() + ":project");
        c.key(f, id.getNamespace(), "title", p.title());
        p.start().ifPresent(s -> storyRef(f, "start", s));
        Set<String> chapters = new HashSet<>();
        c.actions(f, "revived", p.rules().worlds().revived());
        p.rules().moves().ifPresent(m -> m.all().forEach(a -> AnimChecks.player(c, f, "moves", a)));
        for (int i = 0; i < p.chapters().size(); i++) {
            ProjectDef.Chapter ch = p.chapters().get(i);
            String cp = "chapters[" + i + "]";
            if (!chapters.add(ch.id()))
                f.error(cp + ".id", "duplicate_id", "chapter '" + ch.id() + "' is declared twice");
            c.key(f, id.getNamespace(), cp + ".title", ch.title());
            storyRef(f, cp + ".entry", ch.entry());
            ch.unlock().ifPresent(u -> c.condition(f, cp + ".unlock", u));
        }
        for (int i = 0; i < p.endings().size(); i++) {
            ProjectDef.Ending e = p.endings().get(i);
            String ep = "endings[" + i + "]";
            if (!chapters.add(e.id()))
                f.error(ep + ".id", "duplicate_id", "'" + e.id() + "' is already a chapter or an ending");
            c.key(f, id.getNamespace(), ep + ".title", e.title());
            e.text().ifPresent(t -> c.key(f, id.getNamespace(), ep + ".text", t));
        }
    }

    private void storyRef(IssueSink.FileScope f, String path, StoryRef ref) {
        switch (ref) {
            case StoryRef.SceneRef s -> c.ref(f, path + ".scene", "scene", reg.scenes(), s.id());
            case StoryRef.DialogueRef d -> c.ref(f, path + ".dialogue", "dialogue", reg.dialogues(), d.id());
            case StoryRef.QuestRef q -> c.ref(f, path + ".quest", "quest", reg.quests(), q.id());
        }
    }

    private void variable(VariableDecl d) {
        IssueSink.FileScope f = sink.file("variables " + d.id().getNamespace() + ":variables");
        String p = "variable " + d.id();
        Value def = d.defaultValue();
        ExprType t = d.type().exprType;
        boolean ok = def.type() == t || (t == ExprType.FLOAT && def.type() == ExprType.INT);
        if (!ok) f.error(p + ".default", "type_error", "default " + def + " does not match type " + d.type().id);
        if (d.type() == VariableDecl.Type.ENUM) {
            if (d.values().isEmpty()) f.error(p + ".values", "invalid_value", "enum variables need values");
            if (def instanceof Value.Str s && !d.values().contains(s.value())) {
                f.error(p + ".default", "invalid_value", "default '" + s.value() + "' is not one of " + d.values());
            }
        } else if (!d.values().isEmpty()) {
            f.error(p + ".values", "invalid_value", "values only apply to enum variables");
        }
        if ((d.min().isPresent() || d.max().isPresent()) && !t.numeric()) {
            f.error(p, "invalid_value", "min/max only apply to int and float variables");
        }
        if (d.min().isPresent()
                && d.max().isPresent()
                && d.min().get() > d.max().get()) {
            f.error(p + ".min", "invalid_value", "min is greater than max");
        }
        if (t.numeric() && ok) {
            double v = def.asDouble();
            if (d.min().filter(m -> v < m).isPresent()
                    || d.max().filter(m -> v > m).isPresent()) {
                f.error(p + ".default", "invalid_value", "default is outside min/max");
            }
        }
        if (d.scope() == VariableDecl.Scope.QUEST) {
            if (d.quest().isEmpty()) f.error(p + ".quest", "invalid_value", "quest-scoped variables need a quest");
            d.quest().ifPresent(q -> c.ref(f, p + ".quest", "quest", reg.quests(), q));
        } else if (d.quest().isPresent()) {
            f.error(p + ".quest", "invalid_value", "quest is only allowed with scope \"quest\"");
        }
        if (d.flag() && d.type() != VariableDecl.Type.BOOL)
            f.error(p + ".flag", "invalid_value", "only bool variables can be flags");
    }

    private void realm(ResourceLocation id, RealmDef r) {
        IssueSink.FileScope f = sink.file("realm " + id);
        String ns = id.getNamespace();
        c.key(f, ns, "name", r.name());
        r.about().ifPresent(k -> c.key(f, ns, "about", k));
        r.shut().ifPresent(k -> c.key(f, ns, "shut", k));
        r.item().ifPresent(i -> c.item(f, "item", i));
        r.require().ifPresent(e -> c.condition(f, "require", e));
        if (r.anchor().isEmpty() && r.changes().stream().allMatch(x -> x.anchor().isEmpty()))
            f.warn("anchor", "missing", "nobody can go there: it has no place");
        for (int i = 0; i < r.changes().size(); i++) {
            RealmDef.Change x = r.changes().get(i);
            String at = "changes[" + i + "].";
            c.condition(f, at + "require", x.require());
            x.name().ifPresent(k -> c.key(f, ns, at + "name", k));
            x.about().ifPresent(k -> c.key(f, ns, at + "about", k));
            x.shut().ifPresent(k -> c.key(f, ns, at + "shut", k));
            x.item().ifPresent(k -> c.item(f, at + "item", k));
        }
        c.actions(f, "first", r.first());
        c.actions(f, "enter", r.enter());
        c.actions(f, "revived", r.rules().revived());
    }

    private void npc(ResourceLocation id, NpcDef n) {
        IssueSink.FileScope f = sink.file("npc " + id);
        String ns = id.getNamespace();
        c.key(f, ns, "name", n.name());
        n.unknownName().ifPresent(k -> c.key(f, ns, "unknownName", k));
        n.dialogue().ifPresent(d -> c.ref(f, "dialogue", "dialogue", reg.dialogues(), d));
        n.seenIf().ifPresent(e -> c.condition(f, "seenIf", e));
        n.aura().ifPresent(e -> c.effect(f, "aura", e));
        n.manner().idle().ifPresent(a -> AnimChecks.npc(c, f, "idle", id, a));
        n.manner().walk().ifPresent(a -> AnimChecks.npc(c, f, "walk", id, a));
        n.manner().run().ifPresent(a -> AnimChecks.npc(c, f, "run", id, a));
        for (int i = 0; i < n.day().size(); i++) {
            Hour h = n.day().get(i);
            String at = "day[" + i + "].";
            h.anim().ifPresent(a -> AnimChecks.npc(c, f, at + "anim", id, a));
            h.dialogue().ifPresent(d -> c.ref(f, at + "dialogue", "dialogue", reg.dialogues(), d));
        }
        n.held().hand().ifPresent(x -> c.item(f, "mainhand", x));
        n.held().offhand().ifPresent(x -> c.item(f, "offhand", x));
        n.held().wears().forEach(x -> c.item(f, "wears", x));
        n.routine().ifPresent(r -> routine(f, id, r));
        reacts(f, id, n);
        n.interaction().ifPresent(i -> {
            c.key(f, ns, "interaction.prompt", i.prompt());
            i.require().ifPresent(r -> c.condition(f, "interaction.require", r));
        });
        n.senses().ifPresent(s -> {
            s.require().ifPresent(r -> c.condition(f, "senses.require", r));
            reaction(f, ns, "senses.suspect", s.suspect());
            reaction(f, ns, "senses.spot", s.spot());
            reaction(f, ns, "senses.lose", s.lose());
            reaction(f, ns, "senses.caught", s.caught());
            if (s.caught().isPresent() && s.chase().isEmpty())
                f.warn("senses.caught", "never_caught", "nobody is caught without \"chase\"");
        });
        for (int i = 0; i < n.barks().size(); i++) {
            NpcDef.Bark b = n.barks().get(i);
            c.key(f, ns, "barks[" + i + "].text", b.text());
            int idx = i;
            b.require().ifPresent(r -> c.condition(f, "barks[" + idx + "].require", r));
        }
    }

    private void reacts(IssueSink.FileScope f, ResourceLocation id, NpcDef n) {
        for (int i = 0; i < n.ties().steps().size(); i++)
            c.key(f, id.getNamespace(), "bond.steps[" + i + "].name", n.ties().steps().get(i).name());
        for (int i = 0; i < n.reacts().size(); i++) {
            var r = n.reacts().get(i);
            String at = "reacts[" + i + "].";
            for (int k = 0; k < r.says().size(); k++)
                c.key(f, id.getNamespace(), at + "says[" + k + "]", r.says().get(k));
            r.anim().ifPresent(a -> AnimChecks.npc(c, f, at + "anim", id, a));
            r.require().ifPresent(e -> c.condition(f, at + "require", e));
            if (r.to() == dev.mce.data.model.React.On.GIFT && r.item().isEmpty())
                f.error(at + "item", "missing_field", "a present needs the thing that is given");
            c.actions(f, at + "do", r.does());
            c.actions(f, at + "last", r.last());
        }
    }

    private void routine(IssueSink.FileScope f, ResourceLocation id, dev.mce.data.model.Routine r) {
        for (int i = 0; i < r.steps().size(); i++) {
            var s = r.steps().get(i);
            String at = "routine.steps[" + i + "].";
            s.item().ifPresent(x -> c.item(f, at + "item", x));
            s.anim().ifPresent(a -> AnimChecks.npc(c, f, at + "anim", id, a));
            s.say().ifPresent(t -> c.key(f, id.getNamespace(), at + "say", t));
            c.actions(f, at + "do", s.does());
        }
    }

    private void reaction(IssueSink.FileScope f, String ns, String path, java.util.Optional<Senses.Reaction> r) {
        r.ifPresent(x -> {
            x.text().ifPresent(t -> c.key(f, ns, path + ".text", t));
            c.actions(f, path + ".do", x.actions());
        });
    }

    private void quest(ResourceLocation id, QuestDef q) {
        IssueSink.FileScope f = sink.file("quest " + id);
        String ns = id.getNamespace();
        c.key(f, ns, "title", q.title());
        q.description().ifPresent(d -> c.key(f, ns, "description", d));
        q.giver().ifPresent(g -> c.ref(f, "giver", "npc", reg.npcs(), g));
        q.next().ifPresent(n -> c.ref(f, "next", "quest", reg.quests(), n));
        q.failIf().ifPresent(e -> c.condition(f, "failIf", e));
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < q.objectives().size(); i++) {
            QuestDef.Objective o = q.objectives().get(i);
            String p = "objectives[" + i + "]";
            if (!ids.add(o.info().id()))
                f.error(p + ".id", "duplicate_id", "objective '" + o.info().id() + "' is declared twice");
            c.key(f, ns, p + ".text", o.info().text());
            switch (o) {
                case QuestDef.Talk t -> {
                    c.ref(f, p + ".npc", "npc", reg.npcs(), t.npc());
                    t.dialogue().ifPresent(d -> c.ref(f, p + ".dialogue", "dialogue", reg.dialogues(), d));
                }
                case QuestDef.Kill k -> {
                    if (!k.entity().tag() && !c.known.entity(k.entity().id()))
                        f.error(
                                p + ".entity",
                                "dangling_ref",
                                "unknown entity " + k.entity().id());
                }
                case QuestDef.Collect col -> {
                    if (!col.item().tag()) c.item(f, p + ".item", col.item().id());
                }
                case QuestDef.Give g -> {
                    c.ref(f, p + ".npc", "npc", reg.npcs(), g.npc());
                    if (!g.item().tag()) c.item(f, p + ".item", g.item().id());
                }
                case QuestDef.FlagObjective fo -> c.condition(f, p + ".when", fo.when());
                case QuestDef.Think t -> {
                    t.when().ifPresent(e -> c.condition(f, p + ".when", e));
                    t.until().ifPresent(e -> c.condition(f, p + ".until", e));
                    t.answer().ifPresent(k -> c.key(f, id.getNamespace(), p + ".answer", k));
                }
                default -> {}
            }
        }
        for (int i = 0; i < q.rewards().size(); i++) {
            String p = "rewards[" + i + "]";
            switch (q.rewards().get(i)) {
                case QuestDef.ItemReward r -> c.item(f, p + ".item", r.item());
                case QuestDef.SetReward r -> c.write(f, p, r.var(), dev.mce.data.model.Enums.SetOp.ASSIGN, r.value());
                case QuestDef.XpReward r -> {}
            }
        }
        c.actions(f, "onComplete", q.onComplete());
        c.actions(f, "onFail", q.onFail());
    }

    private void trigger(ResourceLocation id, TriggerDef t) {
        IssueSink.FileScope f = sink.file("trigger " + id);
        t.require().ifPresent(r -> c.condition(f, "require", r));
        if ((t.repeat() == dev.mce.data.model.Enums.TriggerRepeat.COOLDOWN)
                != t.cooldown().isPresent()) {
            f.error("cooldown", "invalid_value", "cooldown is required exactly when repeat is \"cooldown\"");
        }
        if (t.when().placed() && t.shape().isEmpty()) f.error("shape", "missing_field", "this trigger needs a place");
        if (t.when() == dev.mce.data.model.Enums.TriggerWhen.DOES && t.does().isEmpty())
            f.error("does", "missing_field", "what does the player do?");
        if (t.when() == dev.mce.data.model.Enums.TriggerWhen.HAS && t.of().isEmpty())
            f.error("of", "missing_field", "what does the player carry?");
        if (t.when() == dev.mce.data.model.Enums.TriggerWhen.SAYS && t.of().isEmpty())
            f.error("of", "missing_field", "what does the player write?");
        if (t.when() == dev.mce.data.model.Enums.TriggerWhen.SIGNAL && t.of().isEmpty())
            f.error("of", "missing_field", "which signal?");
        if (t.when() == dev.mce.data.model.Enums.TriggerWhen.KEY && t.of().isEmpty())
            f.error("of", "missing_field", "which key?");
        if (t.when() == dev.mce.data.model.Enums.TriggerWhen.FACT && t.require().isEmpty())
            f.warn("require", "missing_field", "without a condition this never happens");
        if (t.shape().orElse(null) instanceof TriggerDef.Box b
                && (b.min().x() > b.max().x()
                        || b.min().y() > b.max().y()
                        || b.min().z() > b.max().z())) {
            f.error("shape.box", "invalid_value", "box min must be <= max on every axis");
        }
        t.prompt().ifPresent(k -> {
            c.key(f, id.getNamespace(), "prompt", k);
            if (t.when() != dev.mce.data.model.Enums.TriggerWhen.USE)
                f.warn("prompt", "invalid_value", "only a trigger with when \"use\" shows a prompt");
        });
        c.actions(f, "actions", t.actions());
    }

    private Map<String, String> defaultLocales() {
        Map<String, String> out = new HashMap<>();
        reg.projects().forEach((id, p) -> out.put(id.getNamespace(), p.defaultLocale()));
        return out;
    }
}
