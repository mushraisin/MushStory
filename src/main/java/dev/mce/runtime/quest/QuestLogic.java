package dev.mce.runtime.quest;

import dev.mce.data.model.QuestDef;
import java.util.ArrayList;
import java.util.List;

/** Pure quest rules: which objectives are open, when a quest is complete (unit-tested). */
public final class QuestLogic {
    private QuestLogic() {}

    /**
     * Open objectives. Sequential quests open objectives in order up to and including the first
     * required one not done yet (optional ones on the way stay open until the quest ends).
     */
    public static List<QuestDef.Objective> open(QuestDef def, QuestProgress p) {
        List<QuestDef.Objective> out = new ArrayList<>();
        for (QuestDef.Objective o : def.objectives()) {
            if (p.done(o.info().id())) continue;
            out.add(o);
            if (def.sequential() && !o.info().optional()) break;
        }
        return out;
    }

    public static boolean isOpen(QuestDef def, QuestProgress p, String objective) {
        return open(def, p).stream().anyMatch(o -> o.info().id().equals(objective));
    }

    /** Every required objective is done. */
    public static boolean complete(QuestDef def, QuestProgress p) {
        return def.objectives().stream()
                .filter(o -> !o.info().optional())
                .allMatch(o -> p.done(o.info().id()));
    }

    /** The count an objective needs (kill, collect, give), 1 otherwise. */
    public static int needed(QuestDef.Objective o) {
        return switch (o) {
            case QuestDef.Kill k -> k.count();
            case QuestDef.Collect c -> c.count();
            case QuestDef.Give g -> g.count();
            default -> 1;
        };
    }
}
