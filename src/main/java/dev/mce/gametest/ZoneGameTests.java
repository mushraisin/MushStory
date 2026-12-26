package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Rules of a place and where one comes back to (D181). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class ZoneGameTests {
    private ZoneGameTests() {}

    private static ServerPlayer player(GameTestHelper helper, String anchor) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        AnchorStore.get(p.server)
                .put(anchor, new AnchorStore.Anchor(p.level().dimension(), at.x, at.y, at.z, -90));
        return p;
    }

    private static void run(ServerPlayer p, String action) {
        Actions.run(
                p,
                List.of(Action.CODEC
                        .parse(JsonOps.INSTANCE, JsonParser.parseString(action.replace('\'', '"')))
                        .getOrThrow()),
                "gtzone:test");
        tick(p, 2);
    }

    private static void tick(ServerPlayer p, int times) {
        for (int i = 0; i < times; i++) MceServices.get().progress().own("zone").tick(p.server);
    }

    @GameTest(template = "empty", batch = "zone")
    public static void nothingBreaksThere(GameTestHelper helper) {
        ServerPlayer p = player(helper, "gt_zone");
        BlockPos in = p.blockPosition().east(), out = p.blockPosition().east(2);
        ServerLevel l = helper.getLevel();
        l.setBlockAndUpdate(in, Blocks.DIRT.defaultBlockState());
        l.setBlockAndUpdate(out, Blocks.DIRT.defaultBlockState());
        run(
                p,
                "{'type':'zone','name':'a','anchor':'gt_zone','shape':{'box':{'min':[-1.4,-1,-1.4],'max':[1.4,3,1.4]}},'break':false,'harm':false}");
        p.gameMode.destroyBlock(in);
        p.gameMode.destroyBlock(out);
        helper.assertTrue(!l.getBlockState(in).isAir(), "a block of the place was broken");
        helper.assertTrue(l.getBlockState(out).isAir(), "the rules hold outside, too");
        p.setHealth(20);
        p.invulnerableTime = 0;
        p.hurt(l.damageSources().generic(), 5);
        helper.assertTrue(p.getHealth() == 20, "hurt all the same: " + p.getHealth());
        run(p, "{'type':'zone','on':false}");
        p.gameMode.destroyBlock(in);
        helper.assertTrue(l.getBlockState(in).isAir(), "the rules have not ended");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "zone")
    public static void monstersAndTheEdge(GameTestHelper helper) {
        ServerPlayer p = player(helper, "gt_edge");
        ServerLevel l = helper.getLevel();
        Vec3 at = p.position();
        run(
                p,
                "{'type':'zone','anchor':'gt_edge','shape':{'sphere':{'center':[0,0,0],'radius':2}},'monsters':false,'leave':false}");
        Zombie z = EntityType.ZOMBIE.create(l);
        z.moveTo(at.x + 1, at.y, at.z, 0, 0);
        l.addFreshEntity(z);
        p.tickCount = 10;
        tick(p, 1);
        helper.assertTrue(z.isRemoved(), "a monster stays in the place");
        p.setPos(at.x + 4, at.y, at.z);
        tick(p, 1);
        double far = p.position().distanceTo(at);
        helper.assertTrue(far < 2, "the player is out: " + far);
        p.setPos(at.x + 30, at.y, at.z); // the story brought them away
        tick(p, 2);
        helper.assertTrue(p.position().distanceTo(at) > 20, "brought back from far away");
        run(p, "{'type':'zone','on':false}");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "zone")
    public static void whereOneComesBack(GameTestHelper helper) {
        ServerPlayer p = player(helper, "gt_back");
        var back = MceServices.get().progress().own("revive");
        run(p, "{'type':'revive','anchor':'gt_back'}");
        back.tick(p.server);
        BlockPos at = AnchorStore.get(p.server).find("gt_back").map(a -> BlockPos.containing(a.x(), a.y() + 0.01, a.z()))
                .orElseThrow();
        helper.assertTrue(at.equals(p.getRespawnPosition()) && p.isRespawnForced(), "it is at " + p.getRespawnPosition());
        run(p, "{'type':'revive','on':false}");
        helper.assertTrue(p.getRespawnPosition() == null, "still " + p.getRespawnPosition());
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }
}
