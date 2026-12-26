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
}
