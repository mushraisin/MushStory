package dev.mce.gametest;

import static dev.mce.gametest.PowerGameTests.over;
import static dev.mce.gametest.PowerGameTests.player;
import static dev.mce.gametest.PowerGameTests.run;

import com.google.gson.JsonParser;
import dev.mce.runtime.power.Powers;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Large weapons and what several players move together (D283). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class MachineGameTests {
    private MachineGameTests() {}

    private static void does(ServerPlayer p, String story, String name, String what) {
        Powers.told(p, JsonParser.parseString("{'id':" + Powers.id(p.server, story, name) + "," + what + "}").getAsJsonObject());
    }

    /** It is taken, uses up one arrow for a shot, strikes what one looks at and cannot shoot again at once. */
    @GameTest(template = "empty", batch = "gun_bolt", timeoutTicks = 200)
    public static void weaponStrikesWhatOneAimsAt(GameTestHelper h) {
        ServerPlayer p = player(h, "guns");
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().add(new ItemStack(Items.ARROW, 5));
        IronGolem golem = h.spawn(EntityType.IRON_GOLEM, 3, 2, 7);
        golem.setNoAi(true);
        run(p, "guns", "{'type':'gun','name':'one','at':[3,0,2],'reload':5,'harm':20,'item':'minecraft:arrow','used':[{'type':'give','item':'minecraft:apple'}]}");
        h.runAfterDelay(5, () -> {
            Vec3 at = h.absoluteVec(new Vec3(3.5, 2, 0.6));
            p.moveTo(at.x, at.y, at.z, 0, 10);
            does(p, "guns", "one", "'does':'fire'");
            h.assertTrue(p.getInventory().countItem(Items.ARROW) == 5, "nobody stands at it and it shoots");
            does(p, "guns", "one", "'does':'take'");
            does(p, "guns", "one", "'does':'fire'");
            does(p, "guns", "one", "'does':'fire'");
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "nothing has followed when it was taken");
            h.assertTrue(p.getInventory().countItem(Items.ARROW) == 4, "arrows: " + p.getInventory().countItem(Items.ARROW));
            h.assertTrue(golem.getHealth() == golem.getMaxHealth() - 20, "left " + golem.getHealth());
            does(p, "guns", "one", "'does':'leave'");
            over(h, p, "guns");
        });
    }

    /** A ray strikes at once; its blast takes those beside it, and no blocks. */
    @GameTest(template = "empty", batch = "gun_ray", timeoutTicks = 100)
    public static void rayOfWeaponBursts(GameTestHelper h) {
        ServerPlayer p = player(h, "gunray");
        IronGolem golem = h.spawn(EntityType.IRON_GOLEM, 3, 2, 7);
        Pig pig = h.spawn(EntityType.PIG, 5, 2, 7);
        golem.setNoAi(true);
        pig.setNoAi(true);
        run(p, "gunray", "{'type':'gun','name':'one','at':[3,0,2],'look':'ray','speed':0,'harm':10,'burst':4}");
        h.runAfterDelay(5, () -> {
            Vec3 at = h.absoluteVec(new Vec3(3.5, 2, 0.6));
            p.moveTo(at.x, at.y, at.z, 0, 10);
            does(p, "gunray", "one", "'does':'take'");
            does(p, "gunray", "one", "'does':'fire'");
            h.assertTrue(golem.getHealth() == golem.getMaxHealth() - 10, "left " + golem.getHealth());
            h.assertTrue(pig.getHealth() < pig.getMaxHealth(), "the blast has not reached the pig");
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.STONE, 3, 1, 7);
            over(h, p, "gunray");
        });
    }

    /** One alone does not move what needs two; let go it goes back; together they do it and both have what follows. */
    @GameTest(template = "empty", batch = "effort", timeoutTicks = 300)
    public static void effortNeedsAll(GameTestHelper h) {
        ServerPlayer p = player(h, "pulls"), q = player(h, "pulls");
        run(p, "pulls", "{'type':'effort','name':'gate','points':[[2,0,2],[5,0,2]],'need':2,'strict':true,'holds':2,'then':[{'type':'give','item':'minecraft:diamond'}]}");
        h.runAfterDelay(5, () -> {
            stand(h, p, 2.5);
            stand(h, q, 5.5);
            does(p, "pulls", "gate", "'hold':0");
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 0, "one alone has done it");
            does(q, "pulls", "gate", "'hold':0"); // that one is taken
            does(q, "pulls", "gate", "'hold':1");
        });
        h.runAfterDelay(80, () -> {
            does(q, "pulls", "gate", "'hold':-1");
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 0, "too early");
        });
        h.runAfterDelay(130, () -> does(q, "pulls", "gate", "'hold':1"));
        h.runAfterDelay(155, () -> h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 0, "it has not gone back"));
        h.runAfterDelay(185, () -> {
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 1 && q.getInventory().countItem(Items.DIAMOND) == 1, "not done for both");
            q.server.getPlayerList().remove(q);
            over(h, p, "pulls");
        });
    }

    /** What they turn goes with them: half way while they hold, back when they let go, and it stays when it is done. */
    @GameTest(template = "empty", batch = "effort_mover", timeoutTicks = 400)
    public static void effortMovesBuilding(GameTestHelper h) {
        ServerPlayer p = player(h, "lifts");
        h.setBlock(5, 2, 5, net.minecraft.world.level.block.Blocks.IRON_BLOCK);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 2, 5.5)).subtract(p.position());
        run(p, "lifts", ("{'type':'mover','name':'bars','from':[%1$s,%2$s,%3$s],'to':[%1$s,%2$s,%3$s],'stops':[{'move':[0,3,0]}]}")
                .formatted(at.x, at.y + 0.1, at.z));
        run(p, "lifts", "{'type':'effort','name':'wheel','points':[[2,0,2]],'holds':3,'mover':'bars'}");
        h.runAfterDelay(5, () -> {
            stand(h, p, 2.5);
            does(p, "lifts", "wheel", "'hold':0");
        });
        h.runAfterDelay(35, () -> {
            h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.IRON_BLOCK, 5, 2, 5);
            does(p, "lifts", "wheel", "'hold':-1");
        });
        h.runAfterDelay(110, () -> {
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.IRON_BLOCK, 5, 2, 5);
            does(p, "lifts", "wheel", "'hold':0");
        });
        h.runAfterDelay(185, () -> {
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.IRON_BLOCK, 5, 5, 5);
            h.assertTrue(dev.mce.runtime.scene.Movers.at(p.server, "lifts:bars") == 1, "it is not at its stop");
            over(h, p, "lifts");
        });
    }

    /** A character takes the other handle, moves it only with the player, and is free when it is done. */
    @GameTest(template = "empty", batch = "effort_npc", timeoutTicks = 400)
    public static void characterHelps(GameTestHelper h) {
        ServerPlayer p = player(h, "helper");
        var id = net.minecraft.resources.ResourceLocation.parse("gallery:kai");
        var npc = dev.mce.MceServices.get().npcs().spawn(h.getLevel(), id, h.absoluteVec(new Vec3(6.5, 2, 6.5)), 0);
        run(p, "helper", "{'type':'effort','name':'two','points':[[2,0,2],[5,0,2]],'need':2,'strict':true,'holds':2,'npc':'gallery:kai','then':[{'type':'give','item':'minecraft:diamond'}]}");
        h.runAfterDelay(5, () -> stand(h, p, 2.5));
        h.runAfterDelay(120, () -> {
            h.assertTrue(npc.helps, "nobody helps");
            does(p, "helper", "two", "'hold':0");
        });
        h.runAfterDelay(230, () -> {
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 1, "not done by the two");
            h.assertTrue(!npc.helps && !npc.companion(), "the character is not free again");
            npc.discard();
            over(h, p, "helper");
        });
    }

    private static void stand(GameTestHelper h, ServerPlayer p, double x) {
        Vec3 at = h.absoluteVec(new Vec3(x, 2, 3.5));
        p.moveTo(at.x, at.y, at.z, 180, 0);
    }
}
