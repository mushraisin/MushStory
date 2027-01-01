package dev.mce.runtime.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.StoryRegistry;
import dev.mce.data.TestPacks;
import dev.mce.data.model.QuestDef;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class QuestLogicTest {
    private static final StoryRegistry DEMO = TestPacks.load("demo");
    private static final QuestDef FIND = DEMO.quests().get(ResourceLocation.parse("demo:find_lyra"));

    private static List<String> open(QuestProgress p) {
        return QuestLogic.open(FIND, p).stream().map(o -> o.info().id()).toList();
    }

    @Test
    void sequentialOpensInOrderWithOptionalOnTheWay() {
        QuestProgress p = new QuestProgress();
        assertEquals(List.of("talk"), open(p));
        p.done.add("talk");
        assertEquals(List.of("wood"), open(p));
        p.done.add("wood");
        assertEquals(List.of("site", "trust"), open(p), "optional 'site' stays open next to the next required one");
        assertFalse(QuestLogic.complete(FIND, p));
        p.done.add("trust");
        assertTrue(QuestLogic.complete(FIND, p), "optional objectives are not needed");
    }

    @Test
    void neededCounts() {
        assertEquals(8, QuestLogic.needed(FIND.objectives().get(1)));
        assertEquals(1, QuestLogic.needed(FIND.objectives().get(0)));
    }

    @Test
    void progressRoundTripsThroughJson() {
        QuestProgress p = new QuestProgress();
        p.status = QuestProgress.Status.ACTIVE;
        p.done.add("talk");
        p.counts.put("wood", 3);
        p.ox = 1.5;
        p.oy = 64;
        p.oz = -7.25;
        QuestProgress back = QuestProgress.fromJson(p.toJson());
        assertEquals(p.toJson(), back.toJson());
        assertEquals(QuestProgress.Status.ACTIVE, back.status());
        assertEquals(3, back.count("wood"));
    }

    private static QuestDef.Think think(String id) {
        return new QuestDef.Think(
                new QuestDef.Info(id, "k", false, false, java.util.Optional.empty()),
                java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty());
    }

    private static QuestDef with(List<QuestDef.Objective> goals) {
        return new QuestDef("t", java.util.Optional.empty(), dev.mce.data.model.Enums.QuestScope.PLAYER, java.util.Optional.empty(),
                true, goals, List.of(), List.of(), List.of(), java.util.Optional.empty(), java.util.Optional.empty());
    }

    @Test
    void thoughtsHoldNothingUp() {
        QuestProgress p = new QuestProgress();
        QuestDef both = with(List.of(FIND.objectives().get(0), think("a"), FIND.objectives().get(1), think("b")));
        assertEquals(List.of("talk", "a", "b"), QuestLogic.open(both, p).stream().map(o -> o.info().id()).toList());
        p.done.add("talk");
        p.done.add("wood");
        assertTrue(QuestLogic.complete(both, p), "the goals are done");
        QuestDef only = with(List.of(think("a"), think("b")));
        assertTrue(only.thoughts() && !QuestLogic.complete(only, p), "thoughts are closed one by one");
        p.done.add("a");
        p.done.add("b");
        assertTrue(QuestLogic.complete(only, p));
    }
}
