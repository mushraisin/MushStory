package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Force;
import dev.mce.runtime.dialogue.DialogueService;
import dev.mce.runtime.scene.SceneDirector;
import dev.mce.runtime.story.Actions;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D200, D201: an event takes nobody's body, everybody around is in it; what the game does to a player. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class LiveGameTests {
    private LiveGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    @GameTest(template = "empty")
    public static void everybodyAroundIsInAnEvent(GameTestHelper helper) {
        var registry = SceneGameTests.registry(
                """
                { "schemaVersion": 1, "duration": 60, "mode": "live", "reach": 40, "tracks": [
                  { "type": "event", "keys": [ { "t": 30, "action": "do", "do": [
                    { "type": "potion", "potion": "minecraft:glowing", "seconds": 5 } ] } ] } ] }
                """);
        var variables = new dev.mce.runtime.variables.VariableStore(() -> registry);
        var known = new dev.mce.runtime.npc.Acquaintances();
        SceneDirector director = new SceneDirector(() -> registry, variables, known);
        director.connect(new DialogueService(() -> registry, variables, known));
        ServerPlayer a = player(helper), b = null;
        try {
            var id = ResourceLocation.fromNamespaceAndPath("gt", "storm");
            helper.assertTrue(director.start(id, a, List.of(a)) == SceneDirector.StartResult.STARTED, "not started");
            helper.assertTrue(director.watching(a.getUUID()).isEmpty(), "the player is free");
            helper.assertTrue(director.start(id, a, List.of(a)) == SceneDirector.StartResult.BUSY, "it happens once");
            b = player(helper);
            for (int i = 0; i < 40; i++) director.tick(a.server);
            helper.assertTrue(a.hasEffect(MobEffects.GLOWING), "who was there");
            helper.assertTrue(b.hasEffect(MobEffects.GLOWING), "who came later");
            for (int i = 0; i < 40; i++) director.tick(a.server);
            helper.assertTrue(director.activeCount() == 0, "it is over");
        } finally {
            director.stopAll(id -> true);
            a.server.getPlayerList().remove(a);
            if (b != null) b.server.getPlayerList().remove(b);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void creaturesComeAndAreBeaten(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        List<Action> then = List.of(new Force.Potion(true, id("luck"), 60, 1, true));
        Actions.run(p, List.of(summon("minecraft:cow", then), summon("minecraft:pig", List.of())), "gtlive:one");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(near(p, EntityType.COW).isEmpty(), "no cow"))
                .thenWaitUntil(() -> helper.assertFalse(near(p, EntityType.PIG).isEmpty(), "no pig")) // both kinds, though neither has a name
                .thenExecute(() -> {
                    helper.assertFalse(p.hasEffect(MobEffects.LUCK), "not beaten yet");
                    near(p, EntityType.COW).forEach(net.minecraft.world.entity.Entity::kill);
                })
                .thenWaitUntil(() -> helper.assertTrue(p.hasEffect(MobEffects.LUCK), "what follows"))
                .thenExecute(() -> leave(p))
                .thenSucceed();
    }

    /** They stand on the ground of the world, which lies a block under the place of the test. */
    private static <T extends net.minecraft.world.entity.Entity> List<T> near(ServerPlayer p, EntityType<T> what) {
        return p.serverLevel().getEntities(what, p.getBoundingBox().inflate(4), e -> e.isAlive());
    }

    @GameTest(template = "empty")
    public static void whatIsDoneAtOnceIsAllDone(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Actions.run(
                p,
                List.of(
                        new Force.Potion(true, id("luck"), 60, 1, true),
                        new Force.Potion(true, id("glowing"), 60, 2, true),
                        new Force.Potion(false, id("luck"), 0, 1, true),
                        new Force.Command("xp add @s 3 levels"),
                        new Force.Command("xp add @s 3 levels")),
                "gtlive:three");
        helper.assertFalse(p.hasEffect(MobEffects.LUCK), "taken away again");
        helper.assertTrue(p.hasEffect(MobEffects.GLOWING), "the one between them");
        helper.assertTrue(p.experienceLevel == 6, "both commands, not " + p.experienceLevel);
        Actions.run(p, List.of(new Force.Potion(false, Optional.empty(), 0, 1, true)), "gtlive:three");
        helper.assertTrue(p.getActiveEffects().isEmpty(), "all of them");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void theStoryGoesOnWithoutAMod(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        List<Action> then = List.of(new Force.Command("effect give @s minecraft:luck 60"));
        Actions.run(
                p,
                List.of(
                        new Force.Potion(true, Optional.of(ResourceLocation.parse("gone:sting")), 5, 1, false),
                        summon("gone:dragon", then)),
                "gtlive:two");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.hasEffect(MobEffects.LUCK), "a being that is gone is beaten"))
                .thenExecute(() -> leave(p))
                .thenSucceed();
    }

    private static Force.Summon summon(String who, List<Action> then) {
        return new Force.Summon(true, "", Optional.of(ResourceLocation.parse(who)), 2, Optional.empty(), 0.5, false, then);
    }

    private static Optional<ResourceLocation> id(String name) {
        return Optional.of(ResourceLocation.withDefaultNamespace(name));
    }

    private static void leave(ServerPlayer p) {
        MceServices.get().progress().forget(p, "gtlive");
        p.server.getPlayerList().remove(p);
    }
}
