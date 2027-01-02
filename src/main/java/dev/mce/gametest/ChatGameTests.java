package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.Overhear;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Characters talk among themselves, the player overhears (D122). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class ChatGameTests {
    private ChatGameTests() {}

    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    private static NpcEntity npc(GameTestHelper helper, String who, int x, int z) {
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.setNpcId(ResourceLocation.parse(who));
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.getLevel().addFreshEntity(npc);
        return npc;
    }

    private static void begin(ServerPlayer p, String ns, String more) {
        Own chat = (Own) Action.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString("{'type':'chat','moves':'stay','pause':0,'speech':[{'npc':'" + ns
                                + ":a','say':'One word','seconds':1,'item':'minecraft:emerald','do':[{'type':'give','item':'minecraft:stick'}]},{'npc':'"
                                + ns + ":b','say':'Another','seconds':1}]," + more + "}"))
                .getOrThrow();
        MceServices.get().progress().own(p, chat, ns);
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper, int x, int z) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return p;
    }

    /** Near by all is understood, and what is given goes to the other's hand. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void isHeardNearBy(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1, 1);
        npc(helper, "gtchata:a", 1, 2);
        NpcEntity b = npc(helper, "gtchata:b", 2, 2);
        begin(
                p,
                "gtchata",
                "'heard':[{'type':'give','item':'minecraft:apple'}],'then':[{'type':'give','item':'minecraft:bone'}]");
        boolean[] had = {false}; // at any moment: on a busy computer the place comes up later
        helper.onEachTick(() -> had[0] |= b.getMainHandItem().is(Items.EMERALD));
        helper.succeedWhen(() -> {
            helper.assertTrue(had[0], "never had it in the hand");
            helper.assertTrue(p.getInventory().countItem(Items.BONE) == 1, "not over yet");
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "the line was understood");
            helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "all was understood");
            helper.assertTrue(b.getMainHandItem().isEmpty(), "the hands are as before");
        });
    }

    /** Whoever stands too far hears that they talk, not what. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void isNotHeardFarAway(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1, 1);
        npc(helper, "gtchatb:a", 1, 3);
        npc(helper, "gtchatb:b", 2, 3);
        begin(
                p,
                "gtchatb",
                "'hear':2,'heard':[{'type':'give','item':'minecraft:apple'}],'then':[{'type':'give','item':'minecraft:bone'}]");
        helper.succeedWhen(() -> {
            helper.assertTrue(p.getInventory().countItem(Items.BONE) == 1, "not over yet");
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 0, "nothing was understood");
            helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 0, "nothing was understood");
        });
    }

    /** Whoever is seen makes them silent, once. */
    // alone: tests beside it load stories anew, and a talk can be lost by that
    @GameTest(template = "empty", batch = "chat_alone", timeoutTicks = 2400)
    public static void stopsWhenNoticed(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.AIR);
        helper.setBlock(new BlockPos(1, 2, 2), Blocks.AIR);
        ServerPlayer p = player(helper, 1, 1);
        NpcEntity a = npc(helper, "gtchatc:a", 1, 2);
        a.setYRot(180);
        a.setYHeadRot(180);
        a.setYBodyRot(180);
        npc(helper, "gtchatc:b", 2, 2);
        begin(
                p,
                "gtchatc",
                "'notice':6,'noticed':[{'type':'give','item':'minecraft:apple'}],'then':[{'type':'give','item':'minecraft:bone'}]");
        // a busy computer brings the place up later: it waits for the glance, then looks that it stays the only one
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.getInventory().countItem(Items.APPLE) > 0, "not noticed"))
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "noticed more than once");
                    helper.assertTrue(p.getInventory().countItem(Items.BONE) == 0, "they do not talk on");
                    MceServices.get().progress().own("chat").stop(p, "gtchatc");
                })
                .thenSucceed();
    }

    /** Whoever speaks to one of them breaks the talk off (D274). */
    @GameTest(template = "empty", batch = "chat_join", timeoutTicks = 2400)
    public static void canBeJoined(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1, 1);
        NpcEntity a = npc(helper, "gtchatd:a", 1, 2);
        npc(helper, "gtchatd:b", 2, 2);
        begin(
                p,
                "gtchatd",
                "'again':true,'joined':[{'type':'give','item':'minecraft:apple'}],'then':[{'type':'give','item':'minecraft:bone'}]");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.getInventory().countItem(Items.STICK) > 0, "nobody talks yet"))
                .thenExecute(() -> {
                    helper.assertTrue(Overhear.join(p, a), "nobody listens");
                    helper.assertTrue(!Overhear.join(p, a), "joined twice");
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        MceServices.get().progress().own("chat").of(p.getUUID(), "") == null, "it goes on"))
                .thenExecute(() -> {
                    helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "once");
                    helper.assertTrue(p.getInventory().countItem(Items.BONE) == 0, "they did not come to the end");
                })
                .thenSucceed();
    }
}
