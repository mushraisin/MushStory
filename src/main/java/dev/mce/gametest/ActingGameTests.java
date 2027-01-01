package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.dialogue.DialogueRunner;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.net.DialoguePayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.variables.VariableStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Characters do what a talk says, and a living talk waits for its player (D147, D148). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class ActingGameTests {
    private ActingGameTests() {}

    /** One player, their talks and the characters of one test. */
    private static final class Stage {
        final GameTestHelper helper;
        final ServerPlayer player;
        final DialogueService talks;
        final String space;
        final List<NpcEntity> npcs = new ArrayList<>();

        @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
        Stage(GameTestHelper helper, String space, String... files) {
            this.helper = helper;
            this.space = space;
            List<RawFile> raw = new ArrayList<>();
            for (int i = 0; i < files.length; i++)
                raw.add(new RawFile(
                        id("talk" + i),
                        FileKind.DIALOGUE,
                        RawFile.Origin.DATAPACK,
                        "gametest",
                        Optional.of(JsonParser.parseString(files[i].replace("@", space + ":"))),
                        Optional.empty()));
            StoryRegistry stories = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(raw, 1);
            talks = new DialogueService(
                    () -> stories, new VariableStore(() -> stories), new dev.mce.runtime.npc.Acquaintances());
            player = helper.makeMockServerPlayerInLevel();
            player.setGameMode(GameType.SURVIVAL);
            var at = helper.absolutePos(new BlockPos(1, 1, 1)).getBottomCenter();
            player.moveTo(at.x, at.y, at.z, 0, 0);
            var server = helper.getLevel().getServer();
            helper.onEachTick(() -> talks.onServerTick(new ServerTickEvent.Post(() -> true, server)));
        }

        ResourceLocation id(String name) {
            return ResourceLocation.fromNamespaceAndPath(space, name);
        }

        NpcEntity npc(String name, int x, int z) {
            NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
            npc.setNpcId(id(name));
            var at = helper.absolutePos(new BlockPos(x, 1, z)).getBottomCenter();
            npc.moveTo(at.x, at.y, at.z, 0, 0);
            helper.getLevel().addFreshEntity(npc);
            npcs.add(npc);
            return npc;
        }

        void start(int talk) {
            var begun = talks.start(player, id("talk" + talk));
            helper.assertTrue(begun == DialogueService.StartResult.STARTED, "did not begin: " + begun);
        }

        DialogueRunner runner() {
            return talks.session(player.getUUID()).orElse(null);
        }

        String node() {
            DialogueRunner r = runner();
            return r == null ? "" : r.node().orElseThrow().id();
        }

        void next() {
            talks.onAdvance(player, new DialoguePayloads.Advance(runner().token(), false));
        }

        void done(BiConsumer<GameTestHelper, Stage> check) {
            helper.succeedWhen(() -> {
                check.accept(helper, this);
                npcs.forEach(NpcEntity::discard);
                player.getServer().getPlayerList().remove(player);
            });
        }
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void goesSitsAndGives(GameTestHelper helper) {
        BlockPos chair = new BlockPos(3, 1, 3);
        helper.setBlock(chair, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        Stage s = new Stage(helper, "gtact", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "act", "next": "b", "acts": [
                    {"who": "@one", "act": "go", "to": "player"},
                    {"who": "@one", "act": "give", "item": "minecraft:bread"},
                    {"who": "@one", "act": "use", "pos": [2, 0.5, 2]}]},
                  {"id": "b", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 1, 4);
        s.start(0);
        s.done((h, x) -> {
            h.assertTrue(x.player.getInventory().countItem(Items.BREAD) == 1, "gives nothing");
            h.assertTrue(x.node().equals("b"), "the talk waits until it sits: " + x.node());
            h.assertTrue(
                    one.position().distanceTo(h.absolutePos(chair).getBottomCenter()) < 0.4, "sits: " + one.position());
            if (x.runner().state() == DialogueRunner.State.AWAIT_ADVANCE) x.next();
            h.assertTrue(one.isNoGravity(), "goes on sitting when the talk is over");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2400) // a busy computer brings the place up late
    public static void whatIsInTheLineComesInItsTime(GameTestHelper helper) {
        Stage s = new Stage(helper, "gtword", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one", "@two"], "nodes": [
                  {"id": "a", "type": "line", "speaker": "@one", "to": "@two", "text": "mce.story.gt.hi", "next": "b",
                   "acts": [{"at": 1, "act": "hold", "item": "minecraft:clock"},
                            {"at": 2, "act": "give", "who": "@two", "to": "@one", "item": "minecraft:apple"}]},
                  {"id": "b", "type": "act", "acts": [{"act": "wait", "seconds": 1}], "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 3, 3), two = s.npc("two", 1, 3);
        s.start(0);
        helper.assertTrue(one.getMainHandItem().isEmpty(), "holds it before its word");
        s.talks.onActed(s.player, new DialoguePayloads.Acted(s.runner().token(), 1));
        helper.assertTrue(one.getMainHandItem().is(Items.CLOCK), "does not hold it at its word");
        helper.assertTrue(two.getMainHandItem().isEmpty(), "gives before its word");
        helper.startSequence()
                .thenIdle(40)
                .thenWaitUntil(() -> { // a body moves only once its part of the world does
                    float want = (float) Math.toDegrees(Math.atan2(one.getX() - two.getX(), two.getZ() - one.getZ()));
                    float off = net.minecraft.util.Mth.degreesDifferenceAbs(one.yBodyRot, want);
                    helper.assertTrue(off < 30, "turns to the one it speaks to: " + off + " after " + one.tickCount);
                })
                .thenExecute(() -> {
                    s.next(); // what was not read is done as well
                    helper.assertTrue(two.getMainHandItem().is(Items.APPLE), "does not give when the line is skipped");
                });
        s.done((h, x) -> {
            h.assertTrue(h.getTick() > 41 && x.runner() == null, "still talks");
            h.assertTrue(one.getMainHandItem().is(Items.APPLE), "has what it was given: " + one.getMainHandItem());
            h.assertTrue(two.getMainHandItem().isEmpty(), "still has it");
            h.assertTrue(one.directed == null && two.directed == null, "nobody leads them any more");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2400, batch = "acting")
    public static void waitsForWhoWalksAway(GameTestHelper helper) {
        Stage s = new Stage(helper, "gtaway", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"],
                 "settings": {"presentation": "hud", "far": 5}, "nodes": [
                  {"id": "a", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        s.npc("one", 1, 3);
        s.start(0);
        var home = s.player.position();
        helper.runAfterDelay(10, () -> s.player.moveTo(home.x + 12, home.y, home.z));
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(s.runner() != null && s.runner().held(), "talks to nobody");
            s.player.moveTo(home.x, home.y, home.z);
        });
        s.done((h, x) -> h.assertTrue(h.getTick() > 50 && !x.runner().held(), "does not go on"));
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void anotherTalkPutsItAside(GameTestHelper helper) {
        Stage s = new Stage(helper, "gtaside", """
                {"schemaVersion": 1, "entry": "a", "settings": {"presentation": "hud"}, "nodes": [
                  {"id": "a", "type": "line", "text": "mce.story.gt.hi", "next": "b"},
                  {"id": "b", "type": "line", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """, """
                {"schemaVersion": 1, "entry": "other", "nodes": [
                  {"id": "other", "type": "line", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        s.start(0);
        s.next();
        helper.assertTrue(!s.talks.held(s.player.getUUID()), "a living talk leaves the player free");
        s.start(1);
        helper.assertTrue(s.node().equals("other") && s.talks.held(s.player.getUUID()), "the new one is not on");
        s.next();
        s.done((h, x) -> h.assertTrue(x.node().equals("b") && !x.runner().held(), "does not go on: " + x.node()));
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void leavesForGood(GameTestHelper helper) {
        Stage s = new Stage(helper, "gtleave", """
                {"schemaVersion": 1, "entry": "a", "nodes": [
                  {"id": "a", "type": "act", "next": "end", "acts": [
                    {"who": "@one", "act": "leave", "pos": [3, 0, 3]}]},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 1, 3);
        s.start(0);
        helper.assertTrue(!one.isRemoved(), "goes at once");
        s.done((h, x) -> h.assertTrue(one.isRemoved() && x.runner() == null, "still there: " + one.position()));
    }

    /** Two places at one word are one way; a thing is taken out of the pockets and stays in the hand. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void goesAWayAndTakes(GameTestHelper helper) {
        Stage s = new Stage(helper, "gtway", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "b", "acts": [
                    {"act": "go", "pos": [3, 0, 0]}, {"act": "go", "pos": [3, 0, 3]}]},
                  {"id": "b", "type": "act", "next": "c", "acts": [
                    {"who": "@one", "act": "take", "item": "minecraft:bread"},
                    {"who": "@one", "act": "take", "item": "minecraft:clock"}]},
                  {"id": "c", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 1, 4);
        s.player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.BREAD, 2));
        var from = s.player.position();
        s.start(0);
        boolean[] first = {false, false};
        helper.onEachTick(() -> {
            if (one.position().distanceTo(from.add(3, 0, 0)) < 1.3) first[0] = true;
            if (!first[0] || first[1] || one.position().distanceTo(from.add(3, 0, 3)) > 1.3) return;
            first[1] = true;
            s.next();
        });
        s.done((h, x) -> {
            h.assertTrue(first[0], "not at the first place: " + one.position() + ", has lived for " + one.tickCount + " of " + helper.getTick() + ", removed " + one.isRemoved() + ", at " + x.node());
            h.assertTrue(first[1], "not at the second place: " + one.position());
            h.assertTrue(x.node().equals("c"), "still takes: " + x.node());
            h.assertTrue(x.player.getInventory().countItem(Items.BREAD) == 1, "did not take one");
            h.assertTrue(one.getMainHandItem().is(Items.BREAD), "holds " + one.getMainHandItem());
        });
    }

    /** The talk begins while the land is still loading: whoever comes up a moment later does what they were told. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void doesItWhenItComesUpLater(GameTestHelper helper) {
        Stage s = new Stage(helper, "gtlate", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end", "acts": [
                    {"act": "go", "pos": [3, 0, 0]}, {"act": "go", "pos": [3, 0, 3]}]},
                  {"id": "end", "type": "end"}]}
                """);
        var from = s.player.position();
        s.start(0);
        NpcEntity[] one = {null};
        helper.runAfterDelay(40, () -> one[0] = s.npc("one", 1, 4));
        s.done((h, x) -> h.assertTrue(
                one[0] != null && one[0].position().distanceTo(from.add(3, 0, 3)) < 1.3, "has not gone: " + (one[0] == null ? "" : one[0].position())));
    }

    /** It is taken in one talk and handed over in another one, by somebody who has to come for it. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void takesALampNowAndGivesItLater(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        BlockPos lamp = new BlockPos(6, 1, 6);
        helper.setBlock(lamp, Blocks.LANTERN);
        Stage s = new Stage(helper, "gtlamp", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "act", "next": "end", "acts": [
                    {"who": "@one", "act": "use", "how": "take", "pos": [5, 0.5, 5], "item": "minecraft:lantern"}]},
                  {"id": "end", "type": "end"}]}
                """, """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "act", "next": "b", "acts": [{"who": "@one", "act": "give", "to": "player"}]},
                  {"id": "b", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 5, 4);
        s.start(0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(s.runner() == null, "still takes it"))
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertBlockPresent(Blocks.AIR, lamp);
                    helper.assertTrue(one.getMainHandItem().is(Items.LANTERN), "holds " + one.getMainHandItem());
                    s.start(1);
                })
                .thenWaitUntil(() -> helper.assertTrue(s.node().equals("b"), "still gives it: " + s.node()))
                .thenExecute(() -> {
                    helper.assertTrue(s.player.getInventory().countItem(Items.LANTERN) == 1, "the player has none");
                    helper.assertTrue(one.getMainHandItem().isEmpty(), "still in the hand");
                    helper.assertTrue(one.distanceTo(s.player) < 3.3, "gives it from afar: " + one.distanceTo(s.player));
                    one.discard();
                    s.player.getServer().getPlayerList().remove(s.player);
                })
                .thenSucceed();
    }

    /** What an author wrote at one word: go there, work, take a thing, come back. Each waits for the one before (D243). */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void oneAfterAnotherInALine(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        helper.setBlock(new BlockPos(6, 1, 6), Blocks.CRAFTING_TABLE);
        Stage s = new Stage(helper, "gtorder", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "b", "acts": [
                    {"at": 1, "act": "go", "pos": [2, 0.5, 5]},
                    {"at": 1, "act": "use", "how": "work", "pos": [5, 0.5, 5], "seconds": 3},
                    {"at": 1, "act": "hold", "item": "minecraft:honey_bottle"},
                    {"at": 1, "act": "go", "to": "player"}]},
                  {"id": "b", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end",
                   "acts": [{"act": "give", "item": "minecraft:honey_bottle"}, {"act": "hold"}]},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 2, 2);
        int[] worked = {0}, far = {0};
        helper.onEachTick(() -> {
            if (s.runner() == null || !s.node().equals("a")) return;
            boolean there = one.position().distanceTo(helper.absolutePos(new BlockPos(6, 1, 6)).getBottomCenter()) < 2.2;
            if (one.getMainHandItem().is(Items.HONEY_BOTTLE) && worked[0] < 55) far[0]++;
            if (there) worked[0]++;
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(one.tickCount >= 5, "the land is not awake yet"))
                .thenExecute(() -> {
                    s.start(0);
                    s.talks.onActed(s.player, new DialoguePayloads.Acted(s.runner().token(), 4));
                    s.next(); // whoever is in a hurry waits too
                })
                .thenWaitUntil(() -> helper.assertTrue(s.node().equals("b"), "still at " + s.node()))
                .thenExecute(() -> {
                    helper.assertTrue(worked[0] >= 55, "worked only " + worked[0]);
                    helper.assertTrue(far[0] == 0, "held it before the work was done");
                    helper.assertTrue(one.distanceTo(s.player) < 3.3, "speaks from afar: " + one.distanceTo(s.player));
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        s.player.getInventory().countItem(Items.HONEY_BOTTLE) == 1, "nothing given"))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(one.getMainHandItem().isEmpty(), "still in the hand");
                    one.discard();
                    s.player.getServer().getPlayerList().remove(s.player);
                })
                .thenSucceed();
    }

    /** With "meanwhile" one walks and talks, and only what comes after the mark waits for the way (D243). */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void talksOnTheWayThenWaits(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Stage s = new Stage(helper, "gtway", """
                {"schemaVersion": 1, "entry": "a", "participants": ["@one"], "nodes": [
                  {"id": "a", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "b", "acts": [
                    {"act": "go", "pos": [6, 0.5, 6], "speed": 0.5, "meanwhile": true}]},
                  {"id": "b", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "c", "acts": [
                    {"at": 1, "act": "wait", "who": "@one"},
                    {"at": 1, "act": "hold", "item": "minecraft:lantern"}]},
                  {"id": "c", "type": "line", "speaker": "@one", "text": "mce.story.gt.hi", "next": "end"},
                  {"id": "end", "type": "end"}]}
                """);
        NpcEntity one = s.npc("one", 1, 2);
        var goal = helper.absolutePos(new BlockPos(6, 1, 6)).getBottomCenter();
        s.start(0);
        helper.startSequence()
                .thenExecuteAfter(5, s::next)
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(s.node().equals("b"), "the next words wait: " + s.node());
                    helper.assertTrue(one.position().distanceTo(goal) > 2, "it is there already");
                    s.talks.onActed(s.player, new DialoguePayloads.Acted(s.runner().token(), 2));
                    helper.assertTrue(one.getMainHandItem().isEmpty(), "does not wait for the way");
                })
                .thenWaitUntil(() -> helper.assertTrue(one.getMainHandItem().is(Items.LANTERN), "never goes on"))
                .thenExecute(() -> {
                    helper.assertTrue(one.position().distanceTo(goal) < 1.6, "goes on before it is there");
                    one.discard();
                    s.player.getServer().getPlayerList().remove(s.player);
                })
                .thenSucceed();
    }
}
