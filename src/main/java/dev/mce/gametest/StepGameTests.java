package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.model.Action;
import dev.mce.data.model.StepDone;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Steps;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Steps of the game that wait for the player, and what comes after a skipped scene (D215). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StepGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "skipped");
    private static final String SCENE = """
            { "schemaVersion": 1, "duration": 100, "tracks": [
              { "type": "event", "keys": [
                { "t": 99, "action": "do", "do": [ { "type": "give", "item": "minecraft:diamond", "count": 1 } ] } ] } ] }
            """;

    private StepGameTests() {}

    /** A new director counts its scenes from the beginning. */
    private static boolean skipped(SceneDirector director, ServerPlayer p) {
        return java.util.stream.IntStream.range(0, 4).anyMatch(i -> director.skip(p, i));
    }

    private static Action read(String json) {
        return Action.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, JsonParser.parseString(json))
                .getOrThrow();
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "steps")
    public static void aStepIsOverWhenAllOfItIsDone(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        List<Action> all = List.of(
                read("{'type':'give','item':'minecraft:stick'}"), read("{'type':'move','pos':[0,0,9]}"));
        List<Action> begun = Steps.begin(p.getUUID(), "gt", all);
        helper.assertTrue(begun.get(0).equals(all.get(0)), "a gift has no end");
        helper.assertTrue(!Steps.over(p.getUUID(), "gt", all), "over before the place is reached");
        Actions.run(p, List.of(new StepDone("gt#1", true)), "test");
        helper.assertTrue(Steps.lost(p.getUUID(), "gt"), "not lost");
        Steps.begin(p.getUUID(), "gt", all);
        helper.assertTrue(!Steps.lost(p.getUUID(), "gt"), "still lost after a new beginning");
        Actions.run(p, ((Action.Move) begun.get(1)).then(), "test");
        helper.assertTrue(Steps.over(p.getUUID(), "gt", all), "not over at the place");
        helper.succeed();
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "steps")
    public static void whoSkipsASharedSceneMissesNothingOfTheStory(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel(), b = helper.makeMockServerPlayerInLevel();
        RawFile file = new RawFile(
                ID, FileKind.SCENE, RawFile.Origin.DATAPACK, "gametest", Optional.of(JsonParser.parseString(SCENE)), Optional.empty());
        StoryRegistry registry = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(List.of(file), 1);
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances known = new Acquaintances();
        SceneDirector director = new SceneDirector(() -> registry, variables, known);
        director.connect(new DialogueService(() -> registry, variables, known));
        helper.assertTrue(director.start(ID, a, List.of(a, b)) == SceneDirector.StartResult.STARTED, "did not start");
        helper.assertTrue(skipped(director, a), "cannot be skipped");
        helper.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 1, "nothing for the one who skipped");
        helper.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 0, "the other one still looks at it");
        skipped(director, b);
        helper.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 1, "nothing for the last one");
        helper.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 1, "twice for the first one");
        helper.succeed();
    }
}
