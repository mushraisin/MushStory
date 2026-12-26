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

    @GameTest(template = "empty", timeoutTicks = 400)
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

    @GameTest(template = "empty", timeoutTicks = 900) // a busy computer brings the place up late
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

    @GameTest(template = "empty", timeoutTicks = 400, batch = "acting")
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

    @GameTest(template = "empty", timeoutTicks = 200)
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

    @GameTest(template = "empty", timeoutTicks = 400)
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
    @GameTest(template = "empty", timeoutTicks = 400)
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
            h.assertTrue(first[0], "not at the first place: " + one.position());
            h.assertTrue(first[1], "not at the second place: " + one.position());
            h.assertTrue(x.node().equals("c"), "still takes: " + x.node());
            h.assertTrue(x.player.getInventory().countItem(Items.BREAD) == 1, "did not take one");
            h.assertTrue(one.getMainHandItem().is(Items.BREAD), "holds " + one.getMainHandItem());
        });
    }
}
