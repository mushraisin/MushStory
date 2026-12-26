package dev.mce.gametest;

import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.Money;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.play.OwnPart;
import dev.mce.runtime.story.Inventories;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D168: the purse is asked before the pockets, pieces belong to each player, some stay where one dies. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class MoneyGameTests {
    private static final String STORY = "gtmoney:one";
    private static final IdOrTag ITEM = new IdOrTag(Money.ITEM, false);

    private MoneyGameTests() {}

    private static ServerPlayer player(GameTestHelper helper, double x, double z) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(x, 1, z));
        p.moveTo(at.x, at.y, at.z);
        MceServices.get().progress().own(p, new Money.Purse(true, 0, 1, 1, 25), STORY);
        return p;
    }

    private static void leave(ServerPlayer... all) {
        for (ServerPlayer p : all) {
            MceServices.get().progress().forget(p, "gtmoney");
            p.server.getPlayerList().remove(p);
        }
    }

    @GameTest(template = "empty")
    public static void purseGoesBeforeThePockets(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1.5, 1.5);
        Inventories.give(p, Money.ITEM, 10, false);
        helper.assertTrue(Fragments.in(p) == 10, "What is given goes into the purse: " + Fragments.in(p));
        helper.assertFalse(p.getInventory().contains(new ItemStack(Fragments.item())), "Not into the pockets");
        helper.assertTrue(Inventories.count(p, ITEM) == 10, "It is counted");
        Inventories.take(p, ITEM, 4);
        helper.assertTrue(Fragments.in(p) == 6, "A price is taken from it");
        MceServices.get().progress().own("purse").stop(p, "");
        Inventories.give(p, Money.ITEM, 3, false);
        helper.assertTrue(
                p.getInventory().countItem(Fragments.item()) == 3, "Without a purse they are things like others");
        Inventories.take(p, ITEM, 8);
        helper.assertTrue(Inventories.count(p, ITEM) == 1, "First from the purse, then from the pockets");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scatteredPiecesBelongToOnePlayer(GameTestHelper helper) {
        ServerPlayer a = player(helper, 1.5, 1.5), b = player(helper, 1.5, 1.5);
        OwnPart<?> part = MceServices.get().progress().own("scatter");
        MceServices.get()
                .progress()
                .own(a, new Money.Scatter("gt", Optional.empty(), 7, 0.4, List.of()), STORY);
        part.load(part.save()); // a new start of the game changes nothing
        part.tick(a.server);
        helper.assertTrue(Fragments.in(a) == 7, "All of them are taken: " + Fragments.in(a));
        helper.assertTrue(Fragments.in(b) == 0, "The other player has none of them");
        helper.assertTrue(part.of(a.getUUID(), "gt") == null, "Nothing is left of it");
        leave(a, b);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "money_lying")
    public static void laidOutPiecesAreThereForEverybody(GameTestHelper helper) {
        BlockPos at = new BlockPos(1, 1, 1);
        helper.setBlock(at.below(), Blocks.STONE);
        helper.setBlock(at, BuiltInRegistries.BLOCK.get(Money.ITEM));
        ServerPlayer a = player(helper, 1.5, 1.5), b = player(helper, 1.5, 1.5);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(Fragments.in(a) == 1, "Once for one: " + Fragments.in(a) + ", purse " + Fragments.kept(a) + ", pockets "
                    + a.getInventory().countItem(Fragments.item()) + ", at " + a.position() + ", piece at "
                    + helper.absolutePos(at) + " " + helper.getBlockState(at));
            helper.assertTrue(Fragments.in(b) == 1, "Once for the other: " + Fragments.in(b));
            helper.assertBlockPresent(BuiltInRegistries.BLOCK.get(Money.ITEM), at);
            leave(a, b);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "money_death")
    public static void someStayWhereThePlayerDies(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1.5, 1.5);
        Inventories.give(p, Money.ITEM, 20, false);
        p.hurt(p.damageSources().genericKill(), 10_000);
        helper.assertTrue(p.isDeadOrDying(), "The player is dead");
        helper.assertTrue(Fragments.in(p) == 15, "A quarter is lost: " + Fragments.in(p));
        helper.assertTrue(
                MceServices.get().progress().own("scatter").of(p.getUUID(), "lost") != null, "It lies where they died");
        MceServices.get().progress().own("scatter").stop(p, "lost");
        leave(p);
        helper.succeed();
    }
}
