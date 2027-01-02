package dev.mce.editor;

import dev.mce.client.ui.Icon;

/** A duel: with whom, how long it goes, what comes after it (D269). */
final class AsksDuel extends Asks {
    AsksDuel(AskScreen on) {
        super(on);
        who().card(c -> {
            pick(c, say("npc"), "npc", "npc");
            pick(c, say("weapon"), "item", "item");
        });
        ask("land", Icon.SKY, TEAL).says(() -> say("look." + text("look", "moon"))).focus(() -> person(text("npc", ""), 0, "")).card(c ->
                kinds(c, "look", "moon", "moon:SKY", "plain:WORLD"));
        ask("strength", Icon.KILL, RED)
                .says(() -> say("duel.has", n(num("lives", 3)), n(num("foe", 3))) + "\n" + say("sec", n(num("time", 26) / 20)))
                .focus(() -> person(text("npc", ""), 0, ""))
                .card(c -> {
                    slide(c, say("lives"), "lives", 3, 1, 9, 1, AsksDuel::n);
                    slide(c, say("foe"), "foe", 3, 1, 9, 1, AsksDuel::n);
                    slide(c, say("answer"), "time", 26, 8, 60, 2, v -> say("sec", n(v / 20)));
                    c.line(say("answer.about"));
                });
        ends("won", "won", Icon.STAR, BLUE);
        ends("lost", "lost", Icon.LOOP, VIOLET);
    }
}
