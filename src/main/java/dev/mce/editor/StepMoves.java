package dev.mce.editor;

import dev.mce.client.ui.Icon;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** The movements a step can show: a few by their names, and all of them in a window of their own (D145). */
final class StepMoves {
    /** Somebody who goes on until told otherwise does it for so long. */
    private static final int AGAIN = 60;

    private StepMoves() {}

    static List<StepPanel.Row> rows(String now) {
        List<StepPanel.Row> out = new ArrayList<>();
        out.add(new StepPanel.Row("+move", I18n.get("mce.moves.more"), Icon.PLUS));
        if (Step.GESTURES.stream().noneMatch(g -> g.id().equals(now))) out.add(row(now));
        for (Step.Gesture g : Step.GESTURES) out.add(row(g.id()));
        return out;
    }

    private static StepPanel.Row row(String with) {
        return new StepPanel.Row(
                with, Called.brief("animation", Step.Gesture.of(with).anim()), Icon.ANIMATION);
    }

    static void pick(Suggest.Known known, String body, String now, Consumer<String> take) {
        MovesScreen.any(known, body, Step.Gesture.of(now).anim(), (id, def) -> {
            String brief = id.startsWith("mce:") ? id.substring(4) : id;
            take.accept(new Step.Gesture(brief, def.loop() ? AGAIN : def.length(), def.hold()).with());
        });
    }
}
