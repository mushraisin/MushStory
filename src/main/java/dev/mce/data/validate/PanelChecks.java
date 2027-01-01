package dev.mce.data.validate;

import dev.mce.data.StoryRegistry;
import dev.mce.data.model.PanelDef;
import net.minecraft.resources.ResourceLocation;

/** Checks of the panels of authors (D236). */
final class PanelChecks {
    private PanelChecks() {}

    static void of(Checks c, IssueSink.FileScope f, String ns, PanelDef d, StoryRegistry reg) {
        d.name().ifPresent(k -> c.key(f, ns, "name", k));
        d.require().ifPresent(e -> c.condition(f, "require", e));
        if (d.window() && d.always()) f.warn("always", "invalid_value", "a window does not open by itself: it needs a key or the action 'panel'");
        for (int i = 0; i < d.parts().size(); i++) {
            PanelDef.Part p = d.parts().get(i);
            String at = "parts[" + i + "].";
            p.text().ifPresent(k -> c.key(f, ns, at + "text", k));
            p.require().ifPresent(e -> c.condition(f, at + "require", e));
            p.item().ifPresent(x -> c.item(f, at + "item", x));
            p.of().ifPresent(o -> {
                if (p.variable()) c.ref(f, at + "of", "variable", reg.variables(), ResourceLocation.parse(o));
                else if (!PanelDef.OWN.contains(o) && !PanelDef.TOLD.contains(o))
                    f.error(at + "of", "invalid_value", "'" + o + "' is no number of the player and no variable");
            });
            c.actions(f, at + "actions", p.actions());
            if (!p.actions().isEmpty() && !d.window()) f.warn(at + "actions", "invalid_value", "nothing can be clicked: this panel is not a window");
        }
    }
}
