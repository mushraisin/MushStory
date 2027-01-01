package dev.mce.editor;

import dev.mce.client.ui.Icon;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** What a scene is made of, always one click away: tiles while nothing is picked, a line of marks beside the rest (D184). */
final class SceneCard {
    private record Put(String name, Icon icon, Runnable does) {}

    final Card card = new Card();
    private final List<Put> all;

    SceneCard(TimelineScreen s) {
        all = List.of(
                new Put("body", Icon.NPC, () -> s.need(s.offers::somebody)),
                new Put("thing", Icon.THING, () -> s.acts.thing()),
                new Put("words", Icon.TALK, () -> s.adds.words()),
                new Put("sound", Icon.SOUND, () -> s.offers.sounds()),
                new Put("sky", Icon.SKY, () -> s.need(s.adds::heaven)),
                new Put("text", Icon.TEXT, () -> s.offers.named("screen_text")),
                new Put("choice", Icon.CHOICE, () -> s.offers.named("control_cursor")),
                new Put("more", Icon.PLUS, () -> s.offer(TimelineScreen.NONE, "tracks")));
    }

    void layout(int left, int top, boolean open) {
        String put = "mce.editor.cut.put";
        card.begin(left, top, open ? I18n.get(put) : "", Icon.PLUS);
        if (open) for (Put p : all) card.tile(p.icon, I18n.get(put + "." + p.name), false, p.does);
        else for (Put p : all.reversed()) card.mark(p.icon, I18n.get(put + "." + p.name), p.does);
        card.end();
    }
}
