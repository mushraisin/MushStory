package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprType;
import dev.mce.data.expr.TypeChecker;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Crossing;
import dev.mce.data.model.Action;
import dev.mce.data.model.StepDone;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Journey;
import dev.mce.data.model.Play;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.Together;
import dev.mce.data.model.VariableDecl;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/**
 * Checks shared by all file validators: references, expressions, variable writes and text keys.
 * Text keys are collected per namespace and resolved at the end against the lang tables.
 */
final class Checks implements TypeChecker.Vars {
    final StoryRegistry reg;
    final KnownIds known;
    /** namespace → key → first place it was used (file + path), for missing-key reports. */
    final Map<String, Map<String, Use>> keys = new HashMap<>();

    record Use(String file, String path) {}

    Checks(StoryRegistry reg, KnownIds known) {
        this.reg = reg;
        this.known = known;
    }

    @Override
    public Optional<ExprType> typeOf(ResourceLocation id) {
        return reg.variable(id).map(d -> d.type().exprType);
    }

    @Override
    public Set<String> enumValues(ResourceLocation id) {
        return reg.variable(id)
                .filter(d -> d.type() == VariableDecl.Type.ENUM)
                .map(d -> Set.copyOf(d.values()))
                .orElse(Set.of());
    }

    void key(IssueSink.FileScope f, String ns, String path, String key) {
        if (ns.equals("mce")) return; // what the mod brings has its words in the files of the mod
        keys.computeIfAbsent(ns, k -> new LinkedHashMap<>()).putIfAbsent(key, new Use(f.file(), path));
        if (!key.startsWith("mce.story.")) f.warn(path, "key_prefix", "story text keys should start with mce.story.");
    }

    void condition(IssueSink.FileScope f, String path, Expr e) {
        expr(f, path, e, ExprType.BOOL);
    }

    void expr(IssueSink.FileScope f, String path, Expr e, ExprType expected) {
        for (TypeChecker.Problem p : TypeChecker.check(e, this, expected)) {
            f.error(join(path, p.path()), "type_error", p.message());
        }
        new ConditionRefs(reg, f).look(e, path);
    }

    /** A write to a variable: it must exist and the value/op must fit its type. */
    void write(IssueSink.FileScope f, String path, ResourceLocation var, Enums.SetOp op, Expr value) {
        Optional<VariableDecl> d = reg.variable(var);
        if (d.isEmpty()) {
            f.error(join(path, "var"), "dangling_ref", "unknown variable " + var);
            return;
        }
        ExprType type = d.get().type().exprType;
        switch (op) {
            case TOGGLE -> {
                if (type != ExprType.BOOL) f.error(join(path, "op"), "type_error", "toggle needs a bool variable");
            }
            case ADD, SUBTRACT -> {
                if (!type.numeric()) f.error(join(path, "op"), "type_error", op.id + " needs a number variable");
                expr(f, join(path, "value"), value, type);
            }
            case ASSIGN -> expr(f, join(path, "value"), value, type);
        }
    }

    /** A talk is looked at: it may name whoever the player speaks to. */
    boolean them;

    void ref(IssueSink.FileScope f, String path, String what, Map<ResourceLocation, ?> map, ResourceLocation id) {
        if (them && what.equals("npc") && id.equals(dev.mce.data.model.DialogueNode.THEM)) return;
        if (!map.containsKey(id)) f.error(path, "dangling_ref", "unknown " + what + " " + id);
    }

    /** The ready effects are absent where the mod's own data is not loaded. */
    void effect(IssueSink.FileScope f, String path, ResourceLocation id) {
        boolean builtIn = id.getNamespace().equals("mce")
                && reg.effects().keySet().stream()
                        .noneMatch(e -> e.getNamespace().equals("mce"));
        if (!builtIn) ref(f, path, "effect", reg.effects(), id);
    }

    /** An animation of a story; the ready ones may be missing when only a story is looked at. */
    private void known(IssueSink.FileScope f, String path, ResourceLocation anim) {
        if (!anim.getNamespace().equals("mce")) ref(f, path, "animation", reg.animations(), anim);
    }

    private Play.Seen seen(IssueSink.FileScope f, String p) {
        Checks c = this;
        return new Play.Seen() {
            @Override
            public void npc(String field, ResourceLocation id) {
                c.ref(f, join(p, field), "npc", reg.npcs(), id);
            }

            @Override
            public void item(String field, ResourceLocation id) {
                c.item(f, join(p, field), id);
            }

            @Override
            public void scene(String field, ResourceLocation id) {
                c.ref(f, join(p, field), "scene", reg.scenes(), id);
            }

            @Override
            public void text(String field, String key) {
                c.text(f, join(p, field), key);
            }

            @Override
            public void actions(String field, List<Action> all) {
                c.actions(f, join(p, field), all);
            }

            @Override
            public void anim(String field, ResourceLocation id) {
                c.known(f, join(p, field), id);
            }

            @Override
            public void anim(String field, ResourceLocation npc, ResourceLocation id) {
                AnimChecks.npc(c, f, join(p, field), npc, id);
            }

            @Override
            public void effect(String field, ResourceLocation id) {
                c.effect(f, join(p, field), id);
            }

            @Override
            public void error(String field, String code, String why) {
                f.error(join(p, field), code, why);
            }
        };
    }

    void item(IssueSink.FileScope f, String path, ResourceLocation id) {
        if (!known.item(id)) f.error(path, "dangling_ref", "unknown item " + id);
    }

    void objective(IssueSink.FileScope f, String path, ResourceLocation quest, String objective) {
        QuestDef q = reg.quests().get(quest);
        if (q != null && q.objectives().stream().noneMatch(o -> o.info().id().equals(objective))) {
            f.error(path, "dangling_ref", "quest " + quest + " has no objective '" + objective + "'");
        }
    }

    void actions(IssueSink.FileScope f, String path, List<Action> actions) {
        for (int i = 0; i < actions.size(); i++) {
            String p = path + "[" + i + "]";
            if (!dev.mce.core.Ready.action(actions.get(i).type()))
                f.warn(join(p, "type"), "no_mechanic", "'" + actions.get(i).type() + "' needs the mod MushStory: Mechanics, it does nothing without it");
            switch (actions.get(i)) {
                case Action.SetVar s -> write(f, p, s.var(), s.op(), s.value());
                case Action.Give g -> item(f, join(p, "item"), g.item());
                case Action.Quest q -> {
                    ref(f, join(p, "quest"), "quest", reg.quests(), q.quest());
                    q.objective().ifPresent(o -> objective(f, join(p, "objective"), q.quest(), o));
                }
                case Action.PlayScene s -> ref(f, join(p, "scene"), "scene", reg.scenes(), s.scene());
                case Action.OpenDialogue d -> ref(f, join(p, "dialogue"), "dialogue", reg.dialogues(), d.dialogue());
                case Action.Reveal r -> ref(f, join(p, "npc"), "npc", reg.npcs(), r.npc());
                case Action.Pair t -> {
                    if (t.npc().isPresent())
                        ref(f, join(p, "npc"), "npc", reg.npcs(), t.npc().get());
                    else if (t.how() != Together.APART)
                        f.error(join(p, "npc"), "missing_field", "who does it with the player?");
                    t.item().ifPresent(item -> item(f, join(p, "item"), item));
                }
                case Action.Teleport t -> {}
                case Action.Message m -> {
                    text(f, join(p, "text"), m.text());
                }
                case Action.Kit k -> kit(f, p, k);
            }
        }
    }

    /** A text of an action; the key itself says which story it belongs to. */
    private void text(IssueSink.FileScope f, String path, String key) {
        String[] parts = key.split("\\.");
        if (parts.length > 2) key(f, parts[2], path, key);
    }

    private void kit(IssueSink.FileScope f, String p, Action.Kit action) {
        switch (action) {
            case Action.Note n -> ref(f, join(p, "note"), "note", reg.notes(), n.note());
            case Action.Chapter ch ->
                part(
                        f,
                        join(p, "chapter"),
                        "chapter",
                        ch.chapter(),
                        x -> x.chapters().stream().map(ProjectDef.Chapter::id));
            case Action.Ending e -> ending(f, join(p, "ending"), e.ending());
            case Action.Words w -> text(f, join(p, "text"), w.text());
            case Action.Title t -> {
                text(f, join(p, "text"), t.text());
                t.sub().ifPresent(s -> text(f, join(p, "sub"), s));
            }
            case Action.Code c -> {
                text(f, join(p, "text"), c.text());
                int n = c.answer().strip().length();
                if (n < 1 || n > 16) f.error(join(p, "answer"), "invalid_value", "a code has 1 to 16 signs");
                actions(f, join(p, "right"), c.right());
                actions(f, join(p, "wrong"), c.wrong());
            }
            case Action.Examine e -> {
                item(f, join(p, "item"), e.item());
                e.text().ifPresent(t -> text(f, join(p, "text"), t));
                e.secret().ifPresent(t -> text(f, join(p, "secret"), t));
                actions(f, join(p, "found"), e.found());
                for (int i = 0; i < e.details().size(); i++) {
                    String at = join(p, "details[" + i + "]");
                    e.details().get(i).text().ifPresent(t -> text(f, join(at, "text"), t));
                    actions(f, join(at, "do"), e.details().get(i).actions());
                }
                if (e.all().isEmpty() && (e.secret().isPresent() || !e.found().isEmpty()))
                    f.warn(p, "examine_side", "nothing can be found: no 'side' is given");
            }
            case Action.Later l -> {
                l.until().ifPresent(e -> condition(f, join(p, "until"), e));
                actions(f, join(p, "do"), l.actions());
            }
            case Action.Random r -> {
                for (int i = 0; i < r.chances().size(); i++)
                    actions(
                            f,
                            join(p, "chances[" + i + "].do"),
                            r.chances().get(i).actions());
            }
            case Action.Timer t -> {
                t.text().ifPresent(x -> text(f, join(p, "text"), x));
                actions(f, join(p, "do"), t.actions());
            }
            case Action.TimerStop t -> {}
            case Action.MoveFree m -> {}
            case Crossing.Realm r -> ref(f, join(p, "realm"), "realm", reg.realms(), r.realm());
            case dev.mce.data.model.Paneled.Panel r -> ref(f, join(p, "panel"), "panel", reg.panels(), r.panel());
            case Crossing.Choose r -> {
                for (int i = 0; i < r.only().size(); i++)
                    ref(f, join(p, "only[" + i + "]"), "realm", reg.realms(), r.only().get(i));
                r.look(seen(f, p));
            }
            case dev.mce.data.model.Roles.Role r -> {
                ref(f, join(p, "role"), "role", reg.roles(), r.role());
                RoleChecks.step(f, join(p, "step"), reg, r);
            }
            case dev.mce.data.model.Roles.Look r -> {
                for (int i = 0; i < r.only().size(); i++) ref(f, join(p, "only[" + i + "]"), "role", reg.roles(), r.only().get(i));
                r.at().ifPresent(x -> ref(f, join(p, "at"), "role", reg.roles(), x));
            }
            case dev.mce.data.model.Standing s -> ref(f, join(p, "folk"), "folk", reg.folks(), s.folk());
            case Play x -> x.look(seen(f, p));
            case Action.Heart h -> {}
            case Action.HeartStop h -> {}
            case StepDone d -> {}
            case Action.Move m -> {
                m.gait().ifPresent(a -> known(f, join(p, "gait"), a));
                m.idle().ifPresent(a -> known(f, join(p, "idle"), a));
                m.text().ifPresent(x -> text(f, join(p, "text"), x));
                actions(f, join(p, "then"), m.then());
                if (m.to().isEmpty() && !m.then().isEmpty())
                    f.warn(p, "move_nowhere", "'then' never runs: no 'pos' to come to is given");
            }
            case Action.Shop s -> {
                text(f, join(p, "text"), s.text());
                for (int i = 0; i < s.goods().size(); i++) {
                    Action.Ware w = s.goods().get(i);
                    String at = join(p, "goods[" + i + "]");
                    item(f, join(at, "item"), w.item());
                    item(f, join(at, "pay"), w.pay());
                    w.require().ifPresent(e -> condition(f, join(at, "require"), e));
                    actions(f, join(at, "do"), w.actions());
                }
            }
            case Action.Check c -> {
                condition(f, join(p, "if"), c.condition());
                actions(f, join(p, "then"), c.then());
                actions(f, join(p, "else"), c.otherwise());
            }
            case Action.Once o -> {
                actions(f, join(p, "do"), o.actions());
                actions(f, join(p, "else"), o.otherwise());
            }
            case Action.Act a -> a.npc().ifPresent(n -> ref(f, join(p, "npc"), "npc", reg.npcs(), n));
            case Action.Walk w -> {
                ref(f, join(p, "npc"), "npc", reg.npcs(), w.npc());
                actions(f, join(p, "then"), w.then());
            }
            case Journey.Stand s -> s.look(seen(f, p), "");
            case Journey.Signal s -> {}
            case Journey.Wear w -> {
                ref(f, join(p, "npc"), "npc", reg.npcs(), w.npc());
                w.wears().forEach(x -> item(f, join(p, "wears"), x));
            }
            case Journey.Face x -> {
                ref(f, join(p, "npc"), "npc", reg.npcs(), x.npc());
                x.anim().ifPresent(a -> ref(f, join(p, "anim"), "animation", reg.animations(), a));
            }
            case Journey.Dress d -> d.npc().ifPresent(n -> ref(f, join(p, "npc"), "npc", reg.npcs(), n));
            case Journey.Word w -> {
                write(f, p, w.into(), Enums.SetOp.ASSIGN, new Expr.Literal(new Value.Str("")));
                actions(f, join(p, "then"), w.then());
            }
            case Action.Filter x -> {}
            case Action.Music m -> {}
            case Action.Effect e -> {
                effect(f, join(p, "effect"), e.effect());
                e.npc().ifPresent(n -> ref(f, join(p, "npc"), "npc", reg.npcs(), n));
            }
            case Action.Door d -> {}
            case Action.Block b -> {}
            case Action.Sound s -> {}
            case Action.Function fn -> {}
        }
    }

    void ending(IssueSink.FileScope f, String path, ResourceLocation id) {
        part(f, path, "ending", id, x -> x.endings().stream().map(ProjectDef.Ending::id));
    }

    private void part(
            IssueSink.FileScope f,
            String path,
            String what,
            ResourceLocation id,
            Function<ProjectDef, Stream<String>> ids) {
        boolean there = reg.projects().values().stream()
                .filter(x -> x.id().getNamespace().equals(id.getNamespace()))
                .flatMap(ids)
                .anyMatch(id.getPath()::equals);
        if (!there) f.error(path, "dangling_ref", "unknown " + what + " " + id);
    }

    /** Whether a story lets the face of its player move; true when there is no story to ask. */
    boolean faces(String story) {
        var all = reg.projects().values().stream()
                .filter(x -> x.id().getNamespace().equals(story))
                .toList();
        return all.isEmpty() || all.stream().anyMatch(x -> x.rules().face().isPresent());
    }

    static String join(String a, String b) {
        if (b.isEmpty()) return a;
        if (a.isEmpty()) return b;
        return b.startsWith("[") ? a + b : a + "." + b;
    }
}
