package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.model.FolkDef;
import dev.mce.data.model.React.On;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Looks over characters who belong together (D281). */
final class FolkChecks {
    private FolkChecks() {}

    static void look(Checks c, StoryRegistry reg, IssueSink.FileScope f, ResourceLocation id, FolkDef d) {
        String ns = id.getNamespace();
        c.key(f, ns, "name", d.name());
        d.about().ifPresent(k -> c.key(f, ns, "about", k));
        d.item().ifPresent(i -> c.item(f, "item", i));
        if (d.members().isEmpty()) f.warn("members", "nothing", "nobody belongs to them");
        for (int i = 0; i < d.members().size(); i++) c.ref(f, "members[" + i + "]", "npc", reg.npcs(), d.members().get(i));
        for (int i = 0; i < d.steps().size(); i++) {
            FolkDef.Step s = d.steps().get(i);
            String at = "steps[" + i + "].";
            c.key(f, ns, at + "name", s.name());
            s.says().ifPresent(k -> c.key(f, ns, at + "says", k));
            c.actions(f, at + "then", s.then());
        }
        for (int i = 0; i < d.deeds().size(); i++) {
            FolkDef.Deed x = d.deeds().get(i);
            String at = "deeds[" + i + "].";
            if (!FolkDef.SEEN.contains(x.to()))
                f.error(at + "to", "invalid_value", "only " + String.join(", ", FolkDef.SEEN.stream().map(o -> o.id).toList()));
            if (x.to() == On.GIFT && x.item().isEmpty()) f.error(at + "item", "nothing", "which thing is a present?");
            x.says().ifPresent(k -> c.key(f, ns, at + "says", k));
            x.require().ifPresent(e -> c.condition(f, at + "require", e));
        }
        c.actions(f, "caught", d.caught());
        for (int i = 0; i < d.others().size(); i++) {
            String at = "others[" + i + "].folk";
            ResourceLocation other = d.others().get(i).folk();
            if (other.equals(id)) f.error(at, "invalid_value", "these are they themselves");
            else c.ref(f, at, "folk", reg.folks(), other);
        }
        for (int i = 0; i < d.lines().size(); i++) {
            FolkDef.Line x = d.lines().get(i);
            String at = "lines[" + i + "].";
            c.key(f, ns, at + "text", x.text());
            x.require().ifPresent(e -> c.condition(f, at + "require", e));
            range(f, at, x.from(), x.to());
        }
        for (int i = 0; i < d.chats().size(); i++) {
            FolkDef.Chat x = d.chats().get(i);
            String at = "chats[" + i + "].";
            List<String> says = x.says();
            if (says.isEmpty()) f.warn(at + "says", "nothing", "nobody says anything");
            for (int j = 0; j < says.size(); j++) c.key(f, ns, at + "says[" + j + "]", says.get(j));
            x.require().ifPresent(e -> c.condition(f, at + "require", e));
            range(f, at, x.from(), x.to());
        }
    }

    private static void range(IssueSink.FileScope f, String at, double from, double to) {
        if (to < from) f.warn(at + "to", "nothing", "this is never said: 'to' is below 'from'");
    }
}
