package dev.mce.runtime.dialogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.TestPacks;
import dev.mce.data.expr.Value;
import dev.mce.data.model.DialogueDef;
import dev.mce.runtime.dialogue.DialogueRunner.Reply;
import dev.mce.runtime.dialogue.DialogueRunner.State;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Pauses, waiting and talks that are put aside (D147, D148). */
class LivingTalkTest {
    private static final ResourceLocation GOLD = ResourceLocation.parse("br:gold");
    private static final String TALK =
            """
            {"entry": "a", "settings": {"presentation": "hud"}, "nodes": [
              {"id": "a", "type": "line", "text": "br.one", "next": "b",
               "acts": [{"at": 1, "act": "wait", "seconds": 2}, {"act": "look", "to": "player"}]},
              {"id": "b", "type": "act", "acts": [{"act": "wait", "seconds": 1}], "next": "c"},
              {"id": "c", "type": "until", "when": {"var": "br:gold", "op": ">=", "value": 3},
               "says": ["br.first", "br.last"], "every": 2, "timeout": 200, "timeoutNext": "late", "next": "d"},
              {"id": "d", "type": "line", "text": "br.good", "next": "e"},
              {"id": "late", "type": "line", "text": "br.late", "next": "e"},
              {"id": "e", "type": "end"}]}
            """;

    private final FakeHost host = new FakeHost(TestPacks.load("branches"));
    private final DialogueRunner runner = new DialogueRunner(
            ResourceLocation.parse("br:living"),
            DialogueDef.CODEC
                    .parse(JsonOps.INSTANCE, JsonParser.parseString(TALK))
                    .getOrThrow(),
            host,
            100);

    private void ticks(int n) {
        for (int i = 0; i < n; i++) runner.tick();
    }

    private void toUntil() {
        runner.start();
        assertEquals(Reply.ACCEPTED, runner.advance(runner.token()));
        ticks(1);
        assertEquals(State.AWAIT_UNTIL, runner.state());
    }

    @Test
    void remarksAreInTheOrderOfTheWords() {
        var line = (dev.mce.data.model.DialogueNode.Line)
                runner.definition().nodes().get(0);
        assertEquals(List.of(0, 1), line.acts().stream().map(c -> c.at()).toList());
        assertEquals(40, line.acts().get(1).pause());
        assertEquals(0, line.acts().get(0).pause());
    }

    @Test
    void remarksCountOnlyForTheLineOfNow() {
        runner.start();
        assertEquals(Reply.STALE_TOKEN, runner.acted(runner.token() + 1, 2));
        assertEquals(Reply.ACCEPTED, runner.acted(runner.token(), 1));
        assertEquals(1, host.acted);
        runner.advance(runner.token());
        assertEquals(1, host.said);
    }

    @Test
    void aNodeWithoutWordsLastsAsLongAsItsRemarks() {
        host.mimes = 5;
        runner.start();
        runner.advance(runner.token());
        assertEquals(State.WAITING, runner.state());
        ticks(4);
        assertEquals(State.WAITING, runner.state());
        ticks(1);
        assertEquals(State.AWAIT_UNTIL, runner.state());
    }

    @Test
    void waitsUntilItHappens() {
        toUntil();
        ticks(20);
        assertEquals(State.AWAIT_UNTIL, runner.state());
        host.store.set(GOLD, host.player, new Value.Int(3));
        ticks(5);
        assertEquals("line:d", host.shown.getLast());
    }

    @Test
    void remindsAndGivesUp() {
        toUntil();
        ticks(130);
        assertEquals(
                List.of("remind:br.first", "remind:br.last", "remind:br.last"),
                host.shown.stream().filter(s -> s.startsWith("remind")).toList());
        ticks(70);
        assertEquals("line:late", host.shown.getLast());
    }

    @Test
    void nobodyIsRemindedFarAwayAndTheAnswerWaits() {
        toUntil();
        host.left = true;
        ticks(130);
        assertFalse(host.shown.getLast().startsWith("remind"), "nobody calls after them");
        host.store.set(GOLD, host.player, new Value.Int(3));
        ticks(5);
        assertEquals(State.AWAIT_ADVANCE, runner.state());
        assertFalse(host.shown.contains("line:d"), "it is said when they are back");
        host.left = false;
        runner.goOn();
        assertEquals("line:d", host.shown.getLast());
    }

    @Test
    void whatIsPutAsideSaysNothingUntilItGoesOn() {
        runner.start();
        runner.hold();
        assertTrue(runner.held());
        assertEquals(Reply.NOT_WAITING, runner.advance(runner.token()));
        ticks(50);
        assertEquals(List.of("line:a"), host.shown);
        runner.goOn();
        assertEquals(List.of("line:a", "line:a"), host.shown);
        assertEquals(Reply.ACCEPTED, runner.advance(runner.token()));
    }

    @Test
    void whatItWaitedForMayComeMeanwhile() {
        toUntil();
        runner.hold();
        ticks(300);
        assertFalse(host.shown.getLast().startsWith("remind"), "nobody reminds while the talk is aside");
        host.store.set(GOLD, host.player, new Value.Int(3));
        ticks(10);
        assertEquals(State.AWAIT_UNTIL, runner.state());
        runner.goOn();
        assertEquals("line:d", host.shown.getLast());
    }
}
