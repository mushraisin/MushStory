package dev.mce.runtime.dialogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.StoryRegistry;
import dev.mce.data.TestPacks;
import dev.mce.data.expr.Value;
import dev.mce.runtime.dialogue.DialogueRunner.Reply;
import dev.mce.runtime.dialogue.DialogueRunner.State;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DialogueRunnerTest {
    private static final StoryRegistry PACK = TestPacks.load("branches");
    private static final ResourceLocation ID = ResourceLocation.parse("br:three");
    private static final ResourceLocation GOLD = ResourceLocation.parse("br:gold");
    private static final ResourceLocation PATH = ResourceLocation.parse("br:path");

    private FakeHost host;
    private DialogueRunner runner;

    @BeforeEach
    void start() {
        assertFalse(PACK.report().hasErrors(), () -> TestPacks.describe(TestPacks.errors(PACK)));
        host = new FakeHost(PACK);
        runner = new DialogueRunner(ID, PACK.dialogues().get(ID), host, 100);
        runner.start();
    }

    private void toChoice() {
        assertEquals(State.AWAIT_ADVANCE, runner.state());
        assertEquals(Reply.ACCEPTED, runner.advance(runner.token()));
        assertEquals(State.AWAIT_CHOICE, runner.state());
    }

    private List<Integer> offered() {
        return host.offers.stream().map(DialogueHost.Offer::index).toList();
    }

    @Test
    void leftBranchRunsConsequencesSetAndWait() {
        toChoice();
        assertEquals(List.of(0, 1, 3), offered(), "rich hidden, vip shown disabled");
        assertFalse(host.offers.get(2).enabled());
        assertEquals(Reply.ACCEPTED, runner.choose(runner.token(), 0));
        assertEquals(Optional.of(new Value.Str("left")), host.store.get(PATH, host.player));
        assertEquals(Optional.of(new Value.Int(5)), host.store.get(GOLD, host.player));
        assertEquals(State.WAITING, runner.state());
        runner.tick();
        runner.tick();
        assertEquals(State.DONE, runner.state());
        assertTrue(host.closed);
    }

    @Test
    void rightBranchIsOnce() {
        toChoice();
        assertEquals(Reply.ACCEPTED, runner.choose(runner.token(), 1));
        assertEquals(List.of("line:hi", "choice:pick", "line:right"), host.shown);
        runner.advance(runner.token());
        assertEquals(State.DONE, runner.state());

        DialogueRunner again = new DialogueRunner(ID, PACK.dialogues().get(ID), host, 500);
        again.start();
        again.advance(again.token());
        assertEquals(List.of(0, 3), offered(), "once option gone");
        assertEquals(Reply.NOT_OFFERED, again.choose(again.token(), 1));
    }

    @Test
    void gatedBranchOpensWithGold() {
        host.store.set(GOLD, host.player, new Value.Int(10));
        toChoice();
        assertEquals(List.of(0, 1, 2, 3), offered());
        assertEquals(Reply.ACCEPTED, runner.choose(runner.token(), 2));
        assertEquals(Optional.of(ResourceLocation.parse("br:rich")), host.ending);
    }

    @Test
    void hackedRepliesAreRejected() {
        assertEquals(Reply.NOT_WAITING, runner.choose(runner.token(), 0), "choice while a line is shown");
        toChoice();
        int token = runner.token();
        assertEquals(Reply.NOT_OFFERED, runner.choose(token, 2), "hidden option");
        assertEquals(Reply.NOT_OFFERED, runner.choose(token, 3), "disabled option");
        assertEquals(Reply.NOT_OFFERED, runner.choose(token, 99), "out of range");
        assertEquals(Reply.NOT_OFFERED, runner.choose(token, -1), "negative");
        assertEquals(Reply.STALE_TOKEN, runner.choose(token - 1, 0), "stale token");
        assertEquals(Reply.NOT_WAITING, runner.advance(token), "advance during a choice");
        assertEquals(State.AWAIT_CHOICE, runner.state());
        assertEquals(Optional.of(new Value.Int(0)), host.store.get(GOLD, host.player), "no side effects");
    }

    @Test
    void conditionIsCheckedAgainAtChoose() {
        host.store.set(GOLD, host.player, new Value.Int(10));
        toChoice();
        host.store.set(GOLD, host.player, new Value.Int(0));
        assertEquals(Reply.NOT_OFFERED, runner.choose(runner.token(), 2));
    }

    @Test
    void timeoutTakesTimeoutNext() {
        toChoice();
        runner.tick();
        runner.tick();
        assertEquals(State.AWAIT_CHOICE, runner.state());
        runner.tick();
        assertEquals("line:slow", host.shown.getLast());
    }

    @Test
    void silenceIsAnAnswerWhenTheTimeIsOver() {
        var def = dev.mce.data.model.DialogueDef.CODEC
                .parse(
                        com.mojang.serialization.JsonOps.INSTANCE,
                        com.google.gson.JsonParser.parseString(
                                "{'entry':'c','nodes':[{'id':'c','type':'choice','options':[{'by':'nod','next':'yes'},{'by':'silent','next':'quiet'}]},"
                                        + "{'id':'yes','type':'line','text':'a.b','next':'e'},{'id':'quiet','type':'line','text':'a.c','next':'e'},{'id':'e','type':'end'}]}"))
                .getOrThrow();
        var quiet = new DialogueRunner(ID, def, host, 100);
        quiet.start();
        for (int i = 0; i < 119; i++) quiet.tick();
        assertEquals(State.AWAIT_CHOICE, quiet.state());
        quiet.tick();
        assertEquals("line:quiet", host.shown.getLast());
    }

    @Test
    void representResendsWithNewToken() {
        toChoice();
        int before = runner.token();
        runner.represent();
        assertEquals(before + 1, runner.token());
        assertEquals("choice:pick", host.shown.getLast());
        assertEquals(Reply.STALE_TOKEN, runner.choose(before, 0));
        assertEquals(Reply.ACCEPTED, runner.choose(runner.token(), 0));
    }

    @Test
    void stopCloses() {
        runner.stop();
        assertTrue(host.closed);
        assertEquals(Reply.NOT_WAITING, runner.advance(runner.token()));
    }

    @Test
    void introduceLineRevealsTheSpeaker() {
        StoryRegistry demo = TestPacks.load("demo");
        ResourceLocation intro = ResourceLocation.parse("demo:lyra_intro");
        FakeHost h = new FakeHost(demo);
        DialogueRunner r = new DialogueRunner(intro, demo.dialogues().get(intro), h, 1);
        r.start();
        assertTrue(h.known.isEmpty(), "not introduced on the first line");
        r.advance(r.token());
        assertTrue(h.known.contains(ResourceLocation.parse("demo:lyra")));
    }

    @Test
    void sceneNodeWaitsForTheSceneToEnd() {
        String json = """
                { "schemaVersion": 1, "entry": "a", "nodes": [
                  { "id": "a", "type": "scene", "scene": "x:cut", "next": "b" },
                  { "id": "b", "type": "line", "text": "mce.story.x.b", "next": "end" },
                  { "id": "end", "type": "end" } ] }
                """;
        ResourceLocation id = ResourceLocation.parse("x:talk");
        StoryRegistry pack = new dev.mce.data.load.StoryLoader(
                        dev.mce.data.load.JsonMigrator.standard(), dev.mce.data.validate.KnownIds.ANY)
                .load(
                        List.of(new dev.mce.data.load.RawFile(
                                id,
                                dev.mce.data.load.FileKind.DIALOGUE,
                                dev.mce.data.load.RawFile.Origin.DATAPACK,
                                "t",
                                Optional.of(com.google.gson.JsonParser.parseString(json)),
                                Optional.empty())),
                        1);
        FakeHost h = new FakeHost(pack);
        DialogueRunner r = new DialogueRunner(id, pack.dialogues().get(id), h, 1);
        r.start();
        assertEquals(State.AWAIT_SCENE, r.state());
        assertTrue(h.suspended, "dialogue UI hidden while the scene plays");
        assertEquals(Reply.NOT_WAITING, r.advance(r.token()), "no advancing during the scene");
        r.resumeAfterScene();
        assertEquals(State.AWAIT_ADVANCE, r.state());
        assertEquals(List.of("scene:x:cut", "line:b"), h.shown);

        FakeHost failed = new FakeHost(pack);
        failed.scenesStart = false;
        DialogueRunner r2 = new DialogueRunner(id, pack.dialogues().get(id), failed, 2);
        r2.start();
        assertEquals(State.AWAIT_ADVANCE, r2.state(), "a scene that cannot start does not block the dialogue");
    }

    @Test
    void leadNodeWaitsForArrivalOnlyWhenAsked() {
        String json = """
                { "schemaVersion": 1, "entry": "a", "nodes": [
                  { "id": "a", "type": "lead", "npc": "x:guide", "path": [[4, 0, 0], [4, 0, 6]], "wait": true, "next": "b" },
                  { "id": "b", "type": "lead", "npc": "x:guide", "path": [[0, 0, 3]], "next": "c" },
                  { "id": "c", "type": "line", "text": "mce.story.x.c", "next": "end" },
                  { "id": "end", "type": "end" } ] }
                """;
        ResourceLocation id = ResourceLocation.parse("x:walk");
        StoryRegistry pack = new dev.mce.data.load.StoryLoader(
                        dev.mce.data.load.JsonMigrator.standard(), dev.mce.data.validate.KnownIds.ANY)
                .load(
                        List.of(new dev.mce.data.load.RawFile(
                                id,
                                dev.mce.data.load.FileKind.DIALOGUE,
                                dev.mce.data.load.RawFile.Origin.DATAPACK,
                                "t",
                                Optional.of(com.google.gson.JsonParser.parseString(json)),
                                Optional.empty())),
                        1);
        assertTrue(
                pack.dialogues().containsKey(id),
                () -> TestPacks.describe(pack.report().issues()));
        FakeHost h = new FakeHost(pack);
        DialogueRunner r = new DialogueRunner(id, pack.dialogues().get(id), h, 1);
        r.start();
        assertEquals(State.AWAIT_LEAD, r.state());
        r.resumeAfterScene();
        assertEquals(State.AWAIT_LEAD, r.state(), "a scene ending does not release a lead wait");
        r.resumeAfterLead();
        assertEquals(State.AWAIT_ADVANCE, r.state(), "second lead does not wait: the line shows while walking");
        assertEquals(List.of("lead:x:guide", "lead:x:guide", "line:c"), h.shown);
    }
}
