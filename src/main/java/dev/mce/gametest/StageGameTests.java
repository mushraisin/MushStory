package dev.mce.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.play.SkipRun;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.stage.Stages;
import dev.mce.runtime.variables.VariableStore;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Locations: worlds an author builds sets in, and scenes that take their players there and back (D214). */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StageGameTests {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt", "far");
    private static final String SCENE = """
            { "schemaVersion": 1, "duration": 20, "anchor": "gt_set", "tracks": [
              { "type": "event", "keys": [
                { "t": 5, "action": "do", "do": [ { "type": "teleport", "pos": [3, 0, 0] } ] } ] } ] }
            """;

    private StageGameTests() {}

    private static String in(ServerPlayer p) {
        return p.level().dimension().location().toString();
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "stage")
    public static void aSceneInALocationTakesThePlayerThereAndBack(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        String home = in(p);
        Vec3 was = p.position();
        Stages.answer(p, "delete", "gt_set"); // the world of the tests is kept
        Stages.answer(p, "new", "FLAT gt_set A set");
        helper.assertTrue(in(p).equals("mce:stage_flat"), "the author is in " + in(p));
        helper.assertTrue(p.level().getBlockState(p.blockPosition().below()).is(Blocks.GRASS_BLOCK), "no grass under the feet");
        Stages.answer(p, "back", "");
        helper.assertTrue(in(p).equals(home) && p.position().distanceTo(was) < 2, "not back: " + in(p) + p.position());

        RawFile file = new RawFile(
                ID, FileKind.SCENE, RawFile.Origin.DATAPACK, "gametest", Optional.of(JsonParser.parseString(SCENE)), Optional.empty());
        StoryRegistry registry = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(List.of(file), 1);
        VariableStore variables = new VariableStore(() -> registry);
        Acquaintances known = new Acquaintances();
        SceneDirector director = new SceneDirector(() -> registry, variables, known);
        director.connect(new DialogueService(() -> registry, variables, known));
        helper.assertTrue(director.start(ID, p, List.of(p)) == SceneDirector.StartResult.STARTED, "did not start");
        helper.assertTrue(director.watching(p.getUUID()).isPresent() && !director.plays(p.getUUID()), "it plays before they are there");
        BlockPos set = BlockPos.containing(AnchorStore.get(p.server).find("gt_set").map(a -> new Vec3(a.x(), a.y(), a.z())).orElseThrow());
        boolean[] seen = new boolean[2];
        JsonObject light = new JsonObject();
        light.addProperty("light", true);
        helper.onEachTick(() -> {
            director.tick(p.server);
            if (SkipRun.on(p.getUUID())) MceServices.get().progress().own("skip").onDone(p, light); // what the client says
            if (!director.plays(p.getUUID())) return;
            seen[0] |= in(p).equals("mce:stage_flat");
            seen[1] |= p.blockPosition().distManhattan(set.offset(0, 0, 3)) <= 1
                    || p.blockPosition().distManhattan(set.offset(3, 0, 0)) <= 1
                    || p.blockPosition().distManhattan(set.offset(-3, 0, 0)) <= 1
                    || p.blockPosition().distManhattan(set.offset(0, 0, -3)) <= 1;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(seen[0], "the scene did not play in the location");
            helper.assertTrue(seen[1], "a place of the scene was not counted from the scene");
            helper.assertTrue(director.activeCount() == 0 && !SkipRun.on(p.getUUID()), "not over");
            helper.assertTrue(in(p).equals(home) && p.position().distanceTo(was) < 2, "not brought back: " + in(p) + p.position());
            Stages.answer(p, "delete", "gt_set");
            helper.assertTrue(AnchorStore.get(p.server).find("gt_set").isEmpty(), "the place is still there");
            p.server.getPlayerList().remove(p);
        });
    }
}
