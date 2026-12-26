package dev.mce.runtime.dialogue;

import dev.mce.data.expr.EvalContext;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.ChoiceOption;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Gesture;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.story.Needs;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** The answers as they go to the player; a closed one says why, also when the author has not said it (D176). */
final class Offers {
    private Offers() {}

    /** The answers of a choice at this moment: used up ones are gone, closed ones are left if they are to be seen. */
    static List<DialogueHost.Offer> open(DialogueNode.Choice c, DialogueHost host, IntFunction<String> key) {
        List<DialogueHost.Offer> out = new ArrayList<>();
        for (int i = 0; i < c.options().size(); i++) {
            ChoiceOption o = c.options().get(i);
            if (o.once() && host.picked(key.apply(i))) continue;
            boolean enabled = allowed(o, host);
            if (enabled || o.showDisabled()) out.add(new DialogueHost.Offer(i, o, enabled));
        }
        return List.copyOf(out);
    }

    /** The answer of who says nothing in time, or -1. */
    static int silent(List<DialogueHost.Offer> offers) {
        return offers.stream()
                .filter(o -> o.enabled() && o.option().by().filter(Gesture.SILENT::equals).isPresent())
                .mapToInt(DialogueHost.Offer::index)
                .findFirst()
                .orElse(-1);
    }

    static boolean allowed(ChoiceOption o, EvalContext facts) {
        return o.require().map(r -> Evaluator.test(r, facts)).orElse(true);
    }

    static List<DialoguePayloads.Option> of(List<DialogueHost.Offer> offers, EvalContext facts) {
        return offers.stream()
                .map(o -> new DialoguePayloads.Option(
                        o.index(),
                        o.option().words(),
                        o.enabled(),
                        o.enabled()
                                ? o.option().disabledReason()
                                : o.option()
                                        .disabledReason()
                                        .or(() -> o.option().require().flatMap(r -> Needs.of(r, facts))),
                        o.option().by().map(g -> g.id).orElse("")))
                .toList();
    }
}
