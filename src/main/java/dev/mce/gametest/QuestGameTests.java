package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.quest.QuestService;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.trigger.TriggerService;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M6 acceptance: a 3-step quest survives save/load; a once_per_player trigger fires once per player. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class QuestGameTests {
    private static final ResourceLocation QUEST = ResourceLocation.fromNamespaceAndPath("gt", "three");
    private static final ResourceLocation TRIGGER = ResourceLocation.fromNamespaceAndPath("gt", "door");
    private static final String QUEST_JSON = """
            { "schemaVersion": 1, "title": "mce.story.gt.three", "objectives": [
              { "id": "a", "kind": "custom", "text": "mce.story.gt.a", "event": "gt:a" },
              { "id": "b", "kind": "custom", "text": "mce.story.gt.b", "event": "gt:b" },
              { "id": "c", "kind": "custom", "text": "mce.story.gt.c", "event": "gt:c" } ] }
            """;
    private static final String TRIGGER_JSON = """
            { "schemaVersion": 1, "shape": { "sphere": { "center": [0, 0, 0], "radius": 3 } },
              "anchor": "gt_door", "actions": [ { "type": "reveal", "npc": "gt:nobody" } ] }
            """;

    private QuestGameTests() {}

    private static StoryRegistry registry() {
        return new StoryLoader(JsonMigrator.standard(), KnownIds.ANY)
                .load(
                        List.of(file(QUEST, FileKind.QUEST, QUEST_JSON), file(TRIGGER, FileKind.TRIGGER, TRIGGER_JSON)),
                        1);
    }

    private static RawFile file(ResourceLocation id, FileKind kind, String json) {
        return new RawFile(
                id,
                kind,
                RawFile.Origin.DATAPACK,
                "gametest",
                Optional.of(JsonParser.parseString(json)),
                Optional.empty());
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void questSurvivesSaveAndLoad(GameTestHelper helper) {
        StoryRegistry r = registry();
        helper.assertTrue(
                r.quests().containsKey(QUEST),
                "test quest did not load: " + r.report().issues());
        QuestService quests = new QuestService(() -> r, new VariableStore(() -> r));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            helper.assertTrue(quests.start(player, QUEST), "quest did not start");
            quests.event(player, ResourceLocation.parse("gt:a"));
            quests.event(player, ResourceLocation.parse("gt:c")); // not open yet: sequential
            quests.event(player, ResourceLocation.parse("gt:b"));
            String saved = quests.save().toString();

            QuestService loaded = new QuestService(() -> r, new VariableStore(() -> r));
            loaded.load(JsonParser.parseString(saved).getAsJsonObject());
            helper.assertTrue(loaded.state(player.getUUID(), QUEST).equals("active"), "status lost");
            helper.assertTrue(loaded.objectiveDone(player.getUUID(), QUEST, "a"), "objective a lost");
            helper.assertTrue(loaded.objectiveDone(player.getUUID(), QUEST, "b"), "objective b lost");
            helper.assertTrue(!loaded.objectiveDone(player.getUUID(), QUEST, "c"), "c done before it was open");
            loaded.event(player, ResourceLocation.parse("gt:c"));
            helper.assertTrue(loaded.state(player.getUUID(), QUEST).equals("completed"), "quest did not complete");
        } finally {
            player.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void oncePerPlayerTriggerFiresOncePerPlayer(GameTestHelper helper) {
        java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean(true);
        StoryRegistry r = registry();
        helper.assertTrue(
                r.triggers().containsKey(TRIGGER),
                "test trigger did not load: " + r.report().issues());
        TriggerService triggers = new TriggerService(() -> r, p -> busy.get(), p -> false);
        ServerPlayer a = helper.makeMockServerPlayerInLevel();
        ServerPlayer b = helper.makeMockServerPlayerInLevel();
        AnchorStore anchors = AnchorStore.get(helper.getLevel().getServer());
        try {
            anchors.put("gt_door", new AnchorStore.Anchor(a.level().dimension(), a.getX(), a.getY(), a.getZ(), 0));
            b.moveTo(a.getX() + 50, a.getY(), a.getZ());
            triggers.check(helper.getLevel().getServer());
            helper.assertTrue(
                    !MceServices.get().npcs().acquaintances().knows(a.getUUID(), ResourceLocation.parse("gt:nobody")),
                    "fired while the player was watching a scene");
            busy.set(false);
            triggers.check(helper.getLevel().getServer());
            triggers.check(helper.getLevel().getServer());
            helper.assertTrue(!triggers.fire(a, TRIGGER), "fired twice for the same player");
            helper.assertTrue(triggers.fire(b, TRIGGER), "did not fire for the second player");
            helper.assertTrue(!triggers.fire(b, TRIGGER), "fired twice for the second player");
            helper.assertTrue(
                    MceServices.get().npcs().acquaintances().knows(a.getUUID(), ResourceLocation.parse("gt:nobody")),
                    "entering the area did not run the trigger actions");
        } finally {
            anchors.remove("gt_door");
            a.getServer().getPlayerList().remove(a);
            b.getServer().getPlayerList().remove(b);
        }
        helper.succeed();
    }
}
