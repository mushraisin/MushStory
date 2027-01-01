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
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** SceneDirector world keys are undone when the scene ends (M4 acceptance). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SceneGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "storm");
    private static final String SCENE = """
            { "schemaVersion": 1, "duration": 6, "restoreWorld": true, "tracks": [
              { "type": "world", "keys": [
                { "t": 1, "action": "time", "time": 18000 },
                { "t": 1, "action": "weather", "weather": "thunder" },
                { "t": 2, "action": "block", "pos": [0, 0, 0], "block": "minecraft:stone" },
                { "t": 3, "action": "block", "pos": [0, 0, 0], "block": "minecraft:gold_block" } ] } ] }
            """;

    private SceneGameTests() {}

    private static StoryRegistry registry() {
        return registry(SCENE);
    }

    static StoryRegistry registry(String scene) {
        RawFile file = new RawFile(
                ID,
                FileKind.SCENE,
                RawFile.Origin.DATAPACK,
                "gametest",
                Optional.of(JsonParser.parseString(scene)),
                Optional.empty());
        StoryRegistry r = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(List.of(file), 1);
        if (!r.scenes().containsKey(ID)) throw new IllegalStateException("test scene did not load: " + r.report());
        return r;
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void sceneRestoresTimeWeatherAndBlocks(GameTestHelper helper) {
        StoryRegistry registry = registry();
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances acquaintances = new Acquaintances();
        DialogueService dialogues = new DialogueService(() -> registry, variables, acquaintances);
        SceneDirector director = new SceneDirector(() -> registry, variables, acquaintances);
        director.connect(dialogues);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerLevel level = helper.getLevel();
        BlockPos pos = BlockPos.containing(player.getX(), player.getY(), player.getZ());
        BlockState before = level.getBlockState(pos);
        long time = level.getDayTime();
        boolean thunder = level.getLevelData().isThundering();
        try {
            helper.assertTrue(
                    director.start(ID, player, List.of(player)) == SceneDirector.StartResult.STARTED,
                    "scene did not start");
            for (int i = 0; i < 3; i++) director.tick(level.getServer());
            helper.assertTrue(level.getBlockState(pos).is(Blocks.GOLD_BLOCK), "block key not applied");
            helper.assertTrue(level.getLevelData().isThundering(), "weather key not applied");
            for (int i = 0; i < 3; i++) director.tick(level.getServer());
            helper.assertTrue(director.activeCount() == 0, "scene did not finish");
            helper.assertTrue(level.getBlockState(pos).equals(before), "block not restored");
            helper.assertTrue(level.getDayTime() == time, "time not restored");
            helper.assertTrue(level.getLevelData().isThundering() == thunder, "weather not restored");
        } finally {
            director.stopAll(id -> true);
            player.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void lateJoinerWatchesFromTheCurrentTick(GameTestHelper helper) {
        StoryRegistry registry = registry();
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances acquaintances = new Acquaintances();
        DialogueService dialogues = new DialogueService(() -> registry, variables, acquaintances);
        SceneDirector director = new SceneDirector(() -> registry, variables, acquaintances);
        director.connect(dialogues);
        ServerLevel level = helper.getLevel();
        ServerPlayer first = helper.makeMockServerPlayerInLevel();
        ServerPlayer late = null;
        try {
            director.start(ID, first, List.of(first));
            director.tick(level.getServer());
            director.tick(level.getServer());
            late = helper.makeMockServerPlayerInLevel();
            helper.assertTrue(director.join(late), "late player did not join");
            var shared = director.watching(first.getUUID()).orElseThrow();
            helper.assertTrue(director.watching(late.getUUID()).orElseThrow() == shared, "not the same scene");
            director.tick(level.getServer());
            helper.assertTrue(shared.tick() == 3, "scene clock moved: " + shared.tick());
        } finally {
            director.stopAll(id -> true);
            for (ServerPlayer p : new ServerPlayer[] {first, late}) {
                if (p != null) p.getServer().getPlayerList().remove(p);
            }
        }
        helper.succeed();
    }

    /** A long recorded scene: people with a key every few ticks, a camera, effects. */
    private static String crowded() {
        StringBuilder b = new StringBuilder("{\"schemaVersion\":1,\"duration\":2400,\"tracks\":[");
        for (int actor = 0; actor < 8; actor++) {
            b.append("{\"type\":\"actor\",\"target\":\"a").append(actor).append("\",\"keys\":[");
            for (int t = 0; t < 2400; t += 6) {
                b.append(t == 0 ? "" : ",").append("{\"t\":").append(t);
                b.append(",\"pos\":[").append(Math.sin(t) * 5).append(",0,").append(actor + t * 0.01);
                b.append("],\"smooth\":true}");
            }
            b.append("]},");
        }
        b.append("{\"type\":\"event\",\"keys\":[");
        for (int t = 0; t < 2400; t += 3) {
            b.append(t == 0 ? "" : ",")
                    .append("{\"t\":")
                    .append(t)
                    .append(",\"action\":\"shake\",\"power\":1,\"ticks\":2}");
        }
        return b.append("]}]}").toString();
    }

    /** Budget: 16 scenes at once take the server no more than 1 ms a tick; the bound here is loose. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void sixteenLongScenesAreCheap(GameTestHelper helper) {
        StoryRegistry registry = registry(crowded());
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances acquaintances = new Acquaintances();
        SceneDirector director = new SceneDirector(() -> registry, variables, acquaintances);
        director.connect(new DialogueService(() -> registry, variables, acquaintances));
        List<ServerPlayer> players = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < 16; i++) {
                ServerPlayer p = helper.makeMockServerPlayerInLevel();
                players.add(p);
                helper.assertTrue(
                        director.start(ID, p, List.of(p)) == SceneDirector.StartResult.STARTED, "scene did not start");
            }
            helper.assertTrue(director.activeCount() == 16, "scenes running: " + director.activeCount());
            long start = 0;
            for (int i = 0; i < 1100; i++) {
                if (i == 100) start = System.nanoTime();
                director.tick(helper.getLevel().getServer());
            }
            double ms = (System.nanoTime() - start) / 1e6 / 1000;
            org.slf4j.LoggerFactory.getLogger("MCE")
                    .info("[budget] 16 scenes: {} ms a tick, {} still run", ms, director.activeCount());
            helper.assertTrue(director.activeCount() == 16, "still run: " + director.activeCount());
            helper.assertTrue(ms < 5, "16 scenes take " + ms + " ms a tick");
        } finally {
            director.stopAll(id -> true);
            players.forEach(p -> p.getServer().getPlayerList().remove(p));
        }
        helper.succeed();
    }
}
