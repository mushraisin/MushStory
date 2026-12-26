package dev.mce.runtime.dialogue;

import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.DialogueNode;

/** A talk stands still until something is so (D148); now and then somebody reminds of it. */
final class Awaits {
    /** Ticks between two looks. */
    private static final int LOOKS = 5;

    private final DialogueNode.Until until;
    private final DialogueNode.Do step;
    private final DialogueHost host;
    private int waited, heldFor, near;

    Awaits(DialogueNode.Until until, DialogueHost host) {
        this.until = until;
        this.host = host;
        step = null;
    }

    /** The player gets through something. */
    Awaits(DialogueNode.Do step, DialogueHost host) {
        until = null;
        this.host = host;
        this.step = step;
        host.step(step);
    }

    /** One tick; @return where it goes on, null: not yet */
    String tick() {
        waited++;
        if (step != null) return waited % LOOKS == 0 && !host.travels() && host.stepped(step) ? step.next() : null;
        if (waited % LOOKS == 0 && Evaluator.test(until.when(), host)) return until.next();
        if (until.timeout().filter(t -> waited >= t).isPresent())
            return until.timeoutNext().orElse(until.next());
        int every = Math.max(20, (int) (until.every() * 20));
        // who has gone off to do it is not called after: that time does not count
        if (!until.says().isEmpty() && !host.left(until.npc()) && ++near % every == 0) {
            int n = near / every - 1;
            host.remind(
                    until.npc(), until.says().get(Math.min(n, until.says().size() - 1)));
        }
        return null;
    }

    /** They talk with somebody else meanwhile: time does not run and nobody reminds, but it may well happen now. */
    boolean cameMeanwhile() {
        if (step != null) return ++heldFor % LOOKS == 0 && host.stepped(step);
        return ++heldFor % LOOKS == 0 && Evaluator.test(until.when(), host);
    }
}
