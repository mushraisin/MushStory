package dev.mce.gametest;

import dev.mce.MceServices;
import dev.mce.data.load.FileKind;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.story.StoryOpen;
import java.io.IOException;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a story does while a player cannot take part in it (D258). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class AwayGameTests {
    private AwayGameTests() {}

    private static String at(RemovalGameTests.Story s) {
        return MceServices.get().dialogues().session(s.p().getUUID())
                .map(r -> r.id().getPath() + " " + r.node().map(n -> n.id()).orElse("") + (r.held() ? " waits" : ""))
                .orElse("nothing");
    }

    /** The player has read the line. */
    private static void says(RemovalGameTests.Story s) {
        var talks = MceServices.get().dialogues();
        talks.onAdvance(s.p(), new DialoguePayloads.Advance(talks.session(s.p().getUUID()).orElseThrow().token(), false));
    }

    private static void end(RemovalGameTests.Story s) {
        try {
            s.end();
        } catch (IOException e) {
            s.helper().fail(e.toString());
        }
    }

    private static final String LINE = "{'id':'%s','type':'line','text':'mce.story.NS.%s','next':'%s'%s}";

    private static String line(String id, String next, String more) {
        return LINE.formatted(id, "words." + id, next, more);
    }

    /** A player leaves in the middle of a talk, and the world is closed: it goes on at the same place. */
    @GameTest(template = "empty", batch = "away_left", timeoutTicks = 2400)
    public static void aTalkGoesOnAfterTheWorldWasClosed(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtleft");
        var talks = MceServices.get().dialogues();
        s.save(FileKind.DIALOGUE, "two", "{'entry':'a','nodes':[" + line("a", "b", "") + "," + line("b", "end", "") + ",{'id':'end','type':'end'}]}");
        talks.start(s.p(), s.id("two"), "b");
        talks.startOrQueue(s.p(), s.id("talk"));
        s.is(at(s).equals("two b"), "the talk has not begun: " + at(s));
        StoryOpen.left(s.p());
        var kept = StoryOpen.save();
        talks.stop(s.p());
        StoryOpen.clear();
        StoryOpen.load(kept);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(at(s).equals("two b"), "it does not go on: " + at(s) + ", the player has lived for " + s.p().tickCount + " of " + helper.getTick()))
                .thenExecute(() -> {
                    says(s);
                    s.is(MceServices.get().quests().state(s.p().getUUID(), s.id("wood")).equals("active"), "the next talk was lost");
                    end(s);
                })
                .thenSucceed();
    }

    /** The same for a scene: it goes on at its moment, and what comes after that moment happens. */
    @GameTest(template = "empty", batch = "away_scene", timeoutTicks = 400)
    public static void aSceneGoesOnAfterTheWorldWasClosed(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtscene");
        var scenes = MceServices.get().scenes();
        var quests = MceServices.get().quests();
        s.save(
                FileKind.SCENE,
                "film",
                "{'duration':120,'tracks':[{'type':'event','keys':[{'t':50,'action':'do','do':[{'type':'quest','quest':'NS:wood','action':'start'}]}]}]}");
        scenes.start(s.id("film"), s.p(), java.util.List.of(s.p()));
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    s.is(scenes.watching(s.p().getUUID()).isPresent(), "the scene has not begun");
                    StoryOpen.left(s.p());
                    var kept = StoryOpen.save();
                    scenes.stop(s.p());
                    StoryOpen.clear();
                    StoryOpen.load(kept);
                })
                .thenWaitUntil(() -> helper.assertTrue(scenes.watching(s.p().getUUID()).isPresent(), "it does not go on"))
                .thenExecute(() -> {
                    int at = scenes.watching(s.p().getUUID()).orElseThrow().tick();
                    s.is(at >= 15 && at < 50, "it goes on at " + at);
                    s.is(!quests.state(s.p().getUUID(), s.id("wood")).equals("active"), "what comes later has happened");
                })
                .thenWaitUntil(() -> helper.assertTrue(quests.state(s.p().getUUID(), s.id("wood")).equals("active"), "the rest did not happen"))
                .thenExecute(() -> {
                    scenes.stop(s.p());
                    end(s);
                })
                .thenSucceed();
    }

    /** One of two leaves and comes back while the scene still runs: they see the rest once, and nobody sees it again. */
    @GameTest(template = "empty", batch = "away_shared", timeoutTicks = 400)
    public static void aSharedSceneIsSeenOnce(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtshared");
        var scenes = MceServices.get().scenes();
        s.save(FileKind.SCENE, "film", "{'mode':'global','duration':60,'tracks':[]}");
        scenes.start(s.id("film"), s.p(), java.util.List.of(s.p()));
        StoryOpen.left(s.p()); // and the scene goes on with them, as it does for who has come back
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(scenes.watching(s.p().getUUID()).isEmpty(), "it does not end"))
                .thenExecuteFor(100, () -> helper.assertTrue(scenes.watching(s.p().getUUID()).isEmpty(), "it has begun again"))
                .thenExecute(() -> end(s))
                .thenSucceed();
    }

    /** Somebody has to be found before they say their words; meanwhile others speak. */
    @GameTest(template = "empty", batch = "away_far", timeoutTicks = 300)
    public static void whoIsFarAwayWaitsForThePlayer(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtfar");
        var mce = MceServices.get();
        var near = s.p().position();
        var far = near.add(40, 0, 0);
        var npc = mce.npcs().spawn(s.p().serverLevel(), s.id("kai"), far, 0);
        npc.setNoGravity(true);
        s.save(
                FileKind.DIALOGUE,
                "far",
                "{'settings':{'presentation':'hud'},'entry':'a','nodes':[" + line("a", "end", ",'speaker':'NS:kai'") + ",{'id':'end','type':'end'}]}");
        s.save(FileKind.DIALOGUE, "other", "{'entry':'o','nodes':[" + line("o", "end", "") + ",{'id':'end','type':'end'}]}");
        mce.dialogues().start(s.p(), s.id("far"));
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    s.is(at(s).equals("far a waits"), "they speak to nobody: " + at(s));
                    mce.dialogues().startOrQueue(s.p(), s.id("other"));
                    s.is(at(s).equals("other o"), "the others wait for them: " + at(s));
                    says(s);
                })
                .thenExecuteAfter(5, () -> {
                    s.is(at(s).equals("far a waits"), "it was lost: " + at(s));
                    s.p().moveTo(far.x + 2, far.y, far.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(at(s).equals("far a"), "they say nothing: " + at(s)))
                .thenExecute(() -> {
                    npc.discard();
                    end(s);
                })
                .thenSucceed();
    }
}
