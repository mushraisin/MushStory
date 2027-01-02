package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.data.model.Action;
import dev.mce.data.model.Defend;
import dev.mce.data.model.Force;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Actions;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D270: enemies come in waves to what is guarded. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class DefendGameTests {
    private static final Action WON = potion("minecraft:glowing"), LOST = potion("minecraft:luck");

    private DefendGameTests() {}

    private static Action potion(String id) {
        return new Force.Potion(true, Optional.of(ResourceLocation.parse(id)), 30, 1, true);
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.CREATIVE); // nobody goes for them
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    private static Defend defence(String name, int health, int waves) {
        var wave = new Defend.Wave(List.of(new Defend.Foe(ResourceLocation.parse("minecraft:zombie"), 1, Optional.empty())), 0, List.of());
        return new Defend(
                true, name, Optional.empty(), Optional.empty(), Optional.of(new V3(0, 0, 0)), Optional.empty(), health, 0, true,
                List.of(new V3(2, 0, 2)), java.util.Collections.nCopies(waves, wave), List.of(WON), List.of(LOST));
    }

    private static List<Zombie> zombies(GameTestHelper helper, ServerPlayer p) {
        return helper.getLevel().getEntitiesOfClass(Zombie.class, AABB.ofSize(p.position(), 8, 6, 8), Zombie::isAlive);
    }

    private static void over(ServerPlayer p) {
        Actions.run(p, List.of(new Defend(false, "", Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), 1, 0, true, List.of(), List.of(), List.of(), List.of())), "gt:over");
        p.server.getPlayerList().remove(p);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void allWavesAreBeaten(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Actions.run(p, List.of(defence("won", 1000, 2)), "gtdefend:won");
        int[] beaten = {0};
        helper.onEachTick(() -> zombies(helper, p).forEach(z -> {
            beaten[0]++;
            z.kill();
        }));
        helper.succeedWhen(() -> {
            helper.assertTrue(p.hasEffect(MobEffects.GLOWING), "not won yet");
            helper.assertTrue(beaten[0] == 2, "one in each wave, not " + beaten[0]);
            helper.assertFalse(p.hasEffect(MobEffects.LUCK), "not lost");
            over(p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void whatIsGuardedCanBeBroken(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Actions.run(p, List.of(defence("lost", 5, 1)), "gtdefend:lost");
        helper.succeedWhen(() -> {
            helper.assertTrue(p.hasEffect(MobEffects.LUCK), "not lost yet");
            helper.assertTrue(zombies(helper, p).isEmpty(), "its enemies are gone with it");
            over(p);
        });
    }

    /** Two players in one place of the story share one wave, and both hear how it ended. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void twoPlayersAreInOneDefence(GameTestHelper helper) {
        ServerPlayer a = player(helper), b = player(helper);
        Defend both = defence("both", 1000, 1);
        Actions.run(a, List.of(both), "gtdefend:both");
        Actions.run(b, List.of(both), "gtdefend:both");
        int[] most = {0};
        helper.onEachTick(() -> {
            var all = zombies(helper, a);
            most[0] = Math.max(most[0], all.size());
            if (helper.getTick() > 60) all.forEach(Zombie::kill);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(a.hasEffect(MobEffects.GLOWING) && b.hasEffect(MobEffects.GLOWING), "both have won");
            helper.assertTrue(most[0] == 2, "one and a half for two players, not " + most[0]);
            over(a);
            over(b);
        });
    }
}
