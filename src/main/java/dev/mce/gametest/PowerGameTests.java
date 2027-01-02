package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.power.Powers;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Places without weight, rays and shields (D282). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class PowerGameTests {
    private PowerGameTests() {}

    /** Places without an anchor are counted from where the player stands: the corner of the room. */
    @SuppressWarnings("removal")
    static ServerPlayer player(GameTestHelper h, String story) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        MceServices.get().progress().world().restore(p.server, story);
        for (int x = 0; x <= 7; x++) for (int z = 0; z <= 7; z++) h.setBlock(x, 1, z, Blocks.STONE);
        Vec3 at = h.absoluteVec(new Vec3(0.5, 2, 0.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        return p;
    }

    static void run(ServerPlayer p, String story, String json) {
        Actions.run(p, List.of(Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()), story + ":test");
    }

    static void over(GameTestHelper h, ServerPlayer p, String story) {
        MceServices.get().progress().world().restore(p.server, story);
        p.server.getPlayerList().remove(p);
        h.succeed();
    }

    /** A pig goes up where nothing weighs and has its weight back when it is over. */
    @GameTest(template = "empty", batch = "power_air", timeoutTicks = 400)
    public static void beingsFloatAndComeDown(GameTestHelper h) {
        ServerPlayer p = player(h, "airs");
        Pig pig = h.spawn(EntityType.PIG, 4, 2, 4);
        double ground = pig.getY();
        run(p, "airs", "{'type':'weightless','name':'air','at':[3,0,3],'radius':4,'high':8,'rise':3,'seconds':0.5,'entered':[{'type':'give','item':'minecraft:apple'}]}");
        h.runAfterDelay(80, () -> {
            h.assertTrue(pig.isNoGravity() && pig.getY() > ground + 1, "the pig is at " + (pig.getY() - ground));
            Vec3 in = h.absoluteVec(new Vec3(3.5, 2, 3.5));
            p.moveTo(in.x, in.y, in.z);
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "not told that somebody is in it");
            run(p, "airs", "{'type':'weightless','off':true}");
        });
        h.runAfterDelay(300, () -> {
            h.assertTrue(!pig.isNoGravity() && pig.getY() < ground + 0.1, "the pig has stayed at " + (pig.getY() - ground));
            h.assertTrue(pig.getHealth() == pig.getMaxHealth(), "the fall has hurt it");
            over(h, p, "airs");
        });
    }

    /** It hurts whoever stands in it, tells of it once, and what follows comes when its time is over. */
    @GameTest(template = "empty", batch = "power_ray", timeoutTicks = 300)
    public static void rayStrikesAndEnds(GameTestHelper h) {
        ServerPlayer p = player(h, "rays");
        p.setGameMode(GameType.SURVIVAL);
        Pig pig = h.spawn(EntityType.PIG, 4, 2, 4);
        pig.setNoAi(true);
        run(p, "rays", "{'type':'ray','name':'one','at':[4,0,4],'from':[4,30,4],'width':3,'seconds':0.5,'lasts':3,'harm':4,'hit':[{'type':'give','item':'minecraft:apple'}],'then':[{'type':'give','item':'minecraft:diamond'}]}");
        h.runAfterDelay(40, () -> {
            h.assertTrue(pig.getHealth() < pig.getMaxHealth(), "it does no harm");
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 0, "it has met somebody outside of it");
            Vec3 in = h.absoluteVec(new Vec3(4.5, 2, 4.5));
            p.moveTo(in.x, in.y, in.z);
        });
        h.runAfterDelay(140, () -> {
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "apples: " + p.getInventory().countItem(Items.APPLE));
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 1, "nothing has followed");
            over(h, p, "rays");
        });
    }

    /** Neither a monster nor an arrow gets in, the blows wear it off, and then it breaks. */
    @GameTest(template = "empty", batch = "power_dome", timeoutTicks = 500)
    public static void shieldHoldsUntilItBreaks(GameTestHelper h) {
        ServerPlayer p = player(h, "domes");
        run(p, "domes", "{'type':'dome','name':'one','at':[6,0,6],'radius':3.5,'strength':12,'seconds':0.5,'broken':[{'type':'give','item':'minecraft:apple'}]}");
        Vec3 middle = h.absoluteVec(new Vec3(6.5, 2, 6.5));
        // everything is asked for now: a test that asks for more while its time goes on breaks the server of the tests
        Arrow arrow = new Arrow(h.getLevel(), middle.x - 5, middle.y + 1, middle.z, Items.ARROW.getDefaultInstance(), null);
        Husk husk = h.spawn(EntityType.HUSK, 1, 2, 6);
        husk.setPersistenceRequired(); // one that the story has sent is kept out as well
        husk.goalSelector.removeAllGoals(g -> true);
        husk.targetSelector.removeAllGoals(g -> true);
        h.onEachTick(() -> {
            if (h.getTick() < 20 || Powers.strength(p.server, "domes", "one") <= 0) return;
            husk.getMoveControl().setWantedPosition(middle.x, middle.y, middle.z, 1.2);
            h.assertTrue(husk.position().distanceTo(middle) > 3.2, "it has got in");
        });
        h.runAfterDelay(20, () -> {
            arrow.shoot(1, 0, 0, 2, 0);
            h.getLevel().addFreshEntity(arrow);
        });
        h.runAfterDelay(28, () -> h.assertTrue(arrow.position().distanceTo(middle) > 3, "the arrow has got in"));
        h.succeedWhen(() -> {
            h.assertTrue(Powers.strength(p.server, "domes", "one") < 0, "left " + Powers.strength(p.server, "domes", "one"));
            h.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "nobody was told");
            MceServices.get().progress().world().restore(p.server, "domes");
            p.server.getPlayerList().remove(p);
        });
    }
}
