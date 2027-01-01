package dev.mce.gametest;

import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.net.ScenePayloads.How;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.scene.SceneInstance;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** An author goes back and on in a scene, and to before it (D189). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RewindGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "wound");
    private static final String SCENE = """
            { "schemaVersion": 1, "duration": 300, "tracks": [
              { "type": "world", "keys": [
                { "t": 20, "action": "block", "pos": [0, 0, 0], "block": "minecraft:gold_block" },
                { "t": 60, "action": "block", "pos": [0, 0, 0], "block": "minecraft:stone" } ] },
              { "type": "event", "keys": [
                { "t": 130, "action": "do", "do": [ { "type": "give", "item": "minecraft:diamond", "count": 1 } ] } ] } ] }
            """;

    private RewindGameTests() {}

    private static final class Play implements AutoCloseable {
        final SceneDirector director;
        final ServerPlayer p;
        final ServerLevel level;
        final BlockPos pos;
        final BlockState before;

        @SuppressWarnings("removal")
        Play(GameTestHelper helper, boolean author) {
            RawFile file = new RawFile(
                    ID, FileKind.SCENE, RawFile.Origin.DATAPACK, "gametest", Optional.of(JsonParser.parseString(SCENE)), Optional.empty());
            StoryRegistry registry = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(List.of(file), 1);
            if (!registry.scenes().containsKey(ID)) throw new IllegalStateException("did not load: " + registry.report());
            VariableStore variables = new VariableStore(() -> registry);
            Acquaintances known = new Acquaintances();
            director = new SceneDirector(() -> registry, variables, known);
            director.connect(new DialogueService(() -> registry, variables, known));
            p = helper.makeMockServerPlayerInLevel();
            if (author) p.server.getPlayerList().getOps().add(new ServerOpListEntry(p.getGameProfile(), 4, false)); // op() gives a test server no rights
            level = helper.getLevel();
            pos = BlockPos.containing(p.position());
            before = level.getBlockState(pos);
        }

        void play(int ticks) {
            for (int i = 0; i < ticks; i++) director.tick(level.getServer());
        }

        SceneInstance now() {
            return director.watching(p.getUUID()).orElseThrow(() -> new IllegalStateException("no scene"));
        }

        int diamonds() {
            return p.getInventory().countItem(Items.DIAMOND);
        }

        boolean at(int tick) {
            return Math.abs(now().tick() - tick) <= 3; // a tick is lost where the story changes
        }

        @Override
        public void close() {
            director.stopAll(id -> true);
            level.setBlockAndUpdate(pos, before);
            p.server.getPlayerList().deop(p.getGameProfile());
            p.server.getPlayerList().remove(p);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 2400, batch = "rewind")
    public static void backAndOnInAScene(GameTestHelper helper) {
        try (Play x = new Play(helper, true)) {
            x.director.start(ID, x.p, List.of(x.p));
            x.play(140);
            helper.assertTrue(x.diamonds() == 1 && x.level.getBlockState(x.pos).is(Blocks.STONE), "the scene did not play");
            x.director.rewind.wind(x.p, How.BACK);
            helper.assertTrue(x.at(40), "not 5 seconds back: " + x.now().tick());
            helper.assertTrue(x.diamonds() == 0, "the item has stayed");
            helper.assertTrue(x.level.getBlockState(x.pos).is(Blocks.GOLD_BLOCK), "not the block of that moment");
            x.play(100);
            helper.assertTrue(x.diamonds() == 1, "given " + x.diamonds() + " times");
            x.director.rewind.wind(x.p, How.HOLD);
            x.play(10);
            helper.assertTrue(x.at(140), "it went on: " + x.now().tick());
            x.director.rewind.wind(x.p, How.BACK);
            helper.assertTrue(x.at(120) && x.diamonds() == 0, "a small step: " + x.now().tick());
            x.director.rewind.wind(x.p, How.ON);
            helper.assertTrue(x.at(140) && x.diamonds() == 1, "a small step on: " + x.now().tick());
            x.director.rewind.wind(x.p, How.HOLD);
            x.director.rewind.wind(x.p, How.AGAIN);
            helper.assertTrue(x.at(0) && x.diamonds() == 0, "not its beginning: " + x.now().tick());
            helper.assertTrue(x.level.getBlockState(x.pos).equals(x.before), "the block of the scene is still there");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400, batch = "rewind")
    public static void onceMoreAndBeforeIt(GameTestHelper helper) {
        try (Play x = new Play(helper, true)) {
            x.director.start(ID, x.p, List.of(x.p));
            x.play(305);
            helper.assertTrue(x.director.activeCount() == 0 && x.diamonds() == 1, "the scene is not over");
            x.director.rewind.wind(x.p, How.AGAIN);
            helper.assertTrue(x.at(0) && x.diamonds() == 0, "not once more");
            helper.assertTrue(x.level.getBlockState(x.pos).equals(x.before), "the block of the last time is there");
            x.play(305);
            helper.assertTrue(x.director.activeCount() == 0 && x.diamonds() == 1, "the second time is not over");
            x.director.rewind.wind(x.p, How.BACK);
            helper.assertTrue(x.director.activeCount() == 0 && x.diamonds() == 0, "not before the scene");
            helper.assertTrue(x.level.getBlockState(x.pos).equals(x.before), "the block has stayed");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400, batch = "rewind")
    public static void aPlayerCannot(GameTestHelper helper) {
        try (Play x = new Play(helper, false)) {
            x.director.start(ID, x.p, List.of(x.p));
            x.play(50);
            for (How h : How.values()) x.director.rewind.wind(x.p, h);
            helper.assertTrue(x.at(50), "a player has wound the scene: " + x.now().tick());
        }
        helper.succeed();
    }
}
