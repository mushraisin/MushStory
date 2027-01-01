package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.DirectorySource;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.pack.McePack;
import dev.mce.data.validate.KnownIds;
import dev.mce.runtime.authoring.AuthoringService;
import dev.mce.runtime.authoring.SceneBuilder;
import dev.mce.runtime.scene.AnchorStore;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M7 acceptance: a scene built in game is saved, plays, exports, and the pack loads on its own. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AuthoringGameTests {
    private static final ResourceLocation SCENE = ResourceLocation.fromNamespaceAndPath("gtbuild", "intro");

    private AuthoringGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 2400)
    @SuppressWarnings("removal")
    public static void sceneBuiltInGameExportsAndLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        AuthoringService authoring = MceServices.get().authoring();
        SceneBuilder b = authoring.builder();
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Path project = AuthoringService.project(server, "gtbuild");
        try {
            helper.assertTrue(b.begin(p, SCENE, "gtbuild_intro") == SceneBuilder.Result.OK, "could not start a draft");
            helper.assertTrue(p.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "creator mode is not spectator");
            b.camera(p, 60, false);
            p.moveTo(p.getX() + 4, p.getY() + 2, p.getZ() + 1, 45, 10);
            b.camera(p, 40, false);
            b.say(p, 40, null, "Hello from the editor");
            b.camera(p, 20, true);
            b.undo(p, false);
            b.undo(p, true);
            helper.assertTrue(b.save(p).isEmpty(), "save reported errors");
            b.leave(p);
            helper.assertTrue(p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "game mode not restored");

            StoryRegistry r = MceServices.get().stories().current();
            var scene = r.scenes().get(SCENE);
            helper.assertTrue(
                    scene != null, "saved scene is not loaded: " + r.report().issues());
            helper.assertTrue(scene.duration() == 80, "duration " + scene.duration());
            helper.assertTrue(
                    r.text("en_us", "mce.story.gtbuild.intro.1").equals("Hello from the editor"), "subtitle text lost");
            helper.assertTrue(
                    MceServices.get().scenes().start(SCENE, p, java.util.List.of(p))
                            == dev.mce.runtime.scene.SceneDirector.StartResult.STARTED,
                    "scene does not start");
            MceServices.get().scenes().stop(p);

            Path out = authoring.export(server, "gtbuild", "0.1.0");
            McePack.Contents pack;
            try (InputStream in = Files.newInputStream(out)) {
                pack = McePack.read(in);
            }
            Path fresh = Files.createTempDirectory("mce-fresh");
            McePack.extract(pack, fresh);
            StoryRegistry alone = new StoryLoader(JsonMigrator.standard(), KnownIds.ANY)
                    .load(new DirectorySource(fresh, RawFile.Origin.WORKSPACE, "fresh").read(), 1);
            helper.assertTrue(
                    !alone.report().hasErrors(),
                    "exported pack has errors: " + alone.report().issues());
            helper.assertTrue(scene.equals(alone.scenes().get(SCENE)), "exported scene differs");
            delete(fresh);
            Files.deleteIfExists(out);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        } finally {
            b.leave(p);
            AnchorStore.get(server).remove("gtbuild_intro");
            delete(project);
            MceServices.get().stories().rebuild(server);
            server.getPlayerList().remove(p);
        }
        helper.succeed();
    }

    private static void delete(Path dir) {
        if (!Files.exists(dir)) return;
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
        } catch (java.io.IOException ignored) {
            // test cleanup only
        }
    }

    /** A save with errors leaves the disk alone, text included. */
    @GameTest(template = "empty")
    public static void invalidSaveWritesNothing(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        Path project = AuthoringService.project(server, "gtbroken");
        try {
            var doc = com.google.gson.JsonParser.parseString(
                            "{\"schemaVersion\":1,\"entry\":\"start\",\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"next\":\"nowhere\"}]}")
                    .getAsJsonObject();
            var issues = MceServices.get()
                    .authoring()
                    .save(
                            server,
                            ResourceLocation.fromNamespaceAndPath("gtbroken", "talk"),
                            dev.mce.data.load.FileKind.DIALOGUE,
                            doc,
                            java.util.Map.of("en_us", java.util.Map.of("mce.story.gtbroken.talk.text1", "Hi")));
            helper.assertTrue(!issues.isEmpty(), "a link to a missing node was accepted");
            helper.assertTrue(!Files.exists(project), "a refused save wrote files");
        } catch (java.io.IOException e) {
            helper.fail("save failed: " + e);
        }
        helper.succeed();
    }
}
