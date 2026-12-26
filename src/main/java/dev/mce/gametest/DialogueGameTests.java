package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.dialogue.DialogueRunner;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.net.DialoguePayloads;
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

/** DialogueService against a real (mock) server player: replies, items, cleanup. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DialogueGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "talk");
    private static final String DIALOGUE = """
            { "schemaVersion": 1, "entry": "hi", "nodes": [
              { "id": "hi", "type": "line", "text": "mce.story.gt.hi", "next": "gift" },
              { "id": "gift", "type": "give", "item": "minecraft:bread", "count": 2, "next": "ask" },
              { "id": "ask", "type": "choice", "options": [ { "text": "mce.story.gt.ok", "next": "end" } ] },
              { "id": "end", "type": "end" } ] }
            """;

    private DialogueGameTests() {}

    private static StoryRegistry registry() {
        RawFile file = new RawFile(
                ID,
                FileKind.DIALOGUE,
                RawFile.Origin.DATAPACK,
                "gametest",
                Optional.of(JsonParser.parseString(DIALOGUE)),
                Optional.empty());
        return new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(List.of(file), 1);
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void dialogueRunsAndRejectsBadReplies(GameTestHelper helper) {
        StoryRegistry registry = registry();
        DialogueService service = new DialogueService(
                () -> registry, new VariableStore(() -> registry), new dev.mce.runtime.npc.Acquaintances());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            helper.assertTrue(
                    service.start(player, ID) == DialogueService.StartResult.STARTED, "dialogue did not start");
            DialogueRunner runner = service.session(player.getUUID()).orElseThrow();
            int token = runner.token();
            service.onAdvance(player, new DialoguePayloads.Advance(token - 1, false));
            helper.assertTrue(runner.state() == DialogueRunner.State.AWAIT_ADVANCE, "stale advance accepted");
            service.onAdvance(player, new DialoguePayloads.Advance(token, false));
            helper.assertTrue(runner.state() == DialogueRunner.State.AWAIT_CHOICE, "did not reach the choice");
            helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 2, "give node did not add 2 bread");
            service.onChoose(player, new DialoguePayloads.Choose(runner.token(), 5));
            helper.assertTrue(runner.state() == DialogueRunner.State.AWAIT_CHOICE, "hacked index accepted");
            service.onChoose(player, new DialoguePayloads.Choose(runner.token(), 0));
            helper.assertTrue(service.session(player.getUUID()).isEmpty(), "session not removed at end");
        } finally {
            player.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
