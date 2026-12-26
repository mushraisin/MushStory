package dev.mce.editor;

import dev.mce.client.ui.Icon;
import net.minecraft.client.resources.language.I18n;

/** What a character of a scene can be told to do from the time mark on (D184), in the right column. */
final class BodyCard {
    private final TimelineScreen s;
    final Card card = new Card();

    BodyCard(TimelineScreen s) {
        this.s = s;
    }

    private void step(Step.Does does, String who) {
        s.step();
        s.steps.who(who);
        s.steps.pick(does);
    }

    private void tile(Step.Does does, String who) {
        card.tile(does.icon, I18n.get("mce.editor.cut.do." + does.id()), false, () -> step(does, who));
    }

    /** @param who the character, or empty for none */
    void layout(int left, int top, String who) {
        if (who.isEmpty()) {
            card.none();
            return;
        }
        card.begin(left, top, Script.who(s.tree, who), Icon.NPC);
        if (!who.equals("player")) card.keep(null, () -> s.adds.away(who), null);
        tile(Step.Does.GO, who);
        tile(Step.Does.SAY, who);
        card.tile(Icon.ANIMATION, I18n.get("mce.editor.cut.do.anim"), false, () -> s.adds.anim(who));
        card.tile(Icon.BONE, I18n.get("mce.editor.cut.do.pose"), false, () -> s.acts.pose(who));
        tile(Step.Does.LOOK, who);
        tile(Step.Does.SIT, who);
        tile(Step.Does.TAKE, who);
        tile(Step.Does.GIVE, who);
        card.tile(Icon.RECORD, I18n.get("mce.editor.cut.do.record"), false, () -> s.acts.record(who));
        card.end();
    }
}
