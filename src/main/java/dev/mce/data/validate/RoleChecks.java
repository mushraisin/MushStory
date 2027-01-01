package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.model.Grow;
import dev.mce.data.model.Hero;
import dev.mce.data.model.RoleDef;
import dev.mce.data.model.Roles;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Looks over the characters of the player (D257). */
final class RoleChecks {
    private RoleChecks() {}

    static void look(Checks c, StoryRegistry reg, IssueSink.FileScope f, ResourceLocation id, RoleDef r) {
        String ns = id.getNamespace();
        if (!r.hero().equals(Hero.ME)) c.ref(f, "hero", "npc", reg.npcs(), ResourceLocation.parse(r.hero()));
        r.name().ifPresent(k -> c.key(f, ns, "name", k));
        r.about().ifPresent(k -> c.key(f, ns, "about", k));
        r.shut().ifPresent(k -> c.key(f, ns, "shut", k));
        r.require().ifPresent(e -> c.condition(f, "require", e));
        for (int i = 0; i < r.changes().size(); i++) {
            RoleDef.Change x = r.changes().get(i);
            String at = "changes[" + i + "].";
            c.condition(f, at + "require", x.require());
            x.name().ifPresent(k -> c.key(f, ns, at + "name", k));
            x.about().ifPresent(k -> c.key(f, ns, at + "about", k));
            x.shut().ifPresent(k -> c.key(f, ns, at + "shut", k));
        }
        List<String> steps = r.steps().stream().map(RoleDef.Step::id).toList();
        for (int i = 0; i < r.steps().size(); i++) {
            RoleDef.Step s = r.steps().get(i);
            String at = "steps[" + i + "].";
            if (steps.indexOf(s.id()) != i) f.error(at + "id", "duplicate_id", "there is another step '" + s.id() + "'");
            c.key(f, ns, at + "name", s.name());
            s.about().ifPresent(k -> c.key(f, ns, at + "about", k));
            c.item(f, at + "item", s.item());
            s.require().ifPresent(e -> c.condition(f, at + "require", e));
            for (int j = 0; j < s.needs().size(); j++)
                if (!steps.contains(s.needs().get(j)) || s.needs().get(j).equals(s.id()))
                    f.error(at + "needs[" + j + "]", "dangling_ref", "there is no other step '" + s.needs().get(j) + "'");
            for (int j = 0; j < s.gives().size(); j++) {
                String what = s.gives().get(j).what();
                if (!what.contains(":") && !Grow.GIFTS.contains(what))
                    f.error(at + "gives[" + j + "].what", "invalid_value", "nothing is called '" + what + "'");
            }
            c.actions(f, at + "then", s.then());
        }
        for (int i = 0; i < r.tasks().size(); i++) {
            String at = "tasks[" + i + "].";
            c.ref(f, at + "quest", "quest", reg.quests(), r.tasks().get(i).quest());
            r.tasks().get(i).require().ifPresent(e -> c.condition(f, at + "require", e));
        }
        for (int i = 0; i < r.talks().size(); i++) {
            RoleDef.Talk t = r.talks().get(i);
            String at = "talks[" + i + "].";
            c.ref(f, at + "dialogue", "dialogue", reg.dialogues(), t.dialogue());
            c.key(f, ns, at + "name", t.name());
            t.with().ifPresent(n -> c.ref(f, at + "with", "npc", reg.npcs(), n));
            t.require().ifPresent(e -> c.condition(f, at + "require", e));
        }
        for (int i = 0; i < r.body().items().size(); i++) c.item(f, "items[" + i + "].item", r.body().items().get(i).item());
        c.actions(f, "can", r.body().can());
    }

    static void step(IssueSink.FileScope f, String at, StoryRegistry reg, Roles.Role a) {
        RoleDef r = reg.roles().get(a.role());
        if (r == null || a.how() != Roles.How.LEARN) return;
        if (a.step().isEmpty()) f.error(at, "missing", "what is learned?");
        else if (r.steps().stream().noneMatch(s -> s.id().equals(a.step().get())))
            f.error(at, "dangling_ref", "there is no step '" + a.step().get() + "'");
    }
}
