package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.Reach;
import dev.mce.runtime.story.Actions;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Characters are put, moved and taken away, also where nobody is; a journey without its way (D169, D170). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class JourneyGameTests {
    private JourneyGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        return p;
    }

    private static NpcEntity npc(GameTestHelper helper, String who, Vec3 at) {
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.setNpcId(ResourceLocation.parse(who));
        npc.moveTo(at.x, at.y, at.z, 0, 0);
        helper.getLevel().addFreshEntity(npc);
        return npc;
    }

    /** From above: whoever hangs in the air is put on the ground. */
    private static double apart(Vec3 a, Vec3 b) {
        return a.subtract(b).horizontalDistance();
    }

    private static void run(ServerPlayer p, String story, String action) {
        Actions.run(
                p,
                List.of(Action.CODEC
                        .parse(JsonOps.INSTANCE, JsonParser.parseString(action))
                        .getOrThrow()),
                story + ":test");
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void isPutAndTakenAway(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        NpcEntity npc = npc(helper, "gtstand:one", helper.absoluteVec(new Vec3(3.5, 1, 3.5)));
        run(p, "gtstand", "{'type':'stand','npc':'gtstand:one','pos':[1,0,0]}");
        boolean[] asked = {false};
        helper.succeedWhen(() -> { // at once, or a moment later when the land there is not quite loaded
            if (!asked[0]) {
                helper.assertTrue(
                        apart(npc.position(), p.position().add(1, 0, 0)) < 0.6,
                        "It stands there: " + npc.position() + ", the player at " + p.position());
                asked[0] = true;
                run(p, "gtstand", "{'type':'stand','npc':'gtstand:one','how':'away'}");
            }
            helper.assertTrue(npc.isRemoved(), "It is gone");
            p.server.getPlayerList().remove(p);
        });
    }

    /** The land there is made meanwhile, however fast the ticks of the tests run. */
    @GameTest(template = "empty", timeoutTicks = 12000)
    public static void comesFromWhereNobodyIs(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Vec3 far = p.position().add(3000, 0, 0);
        AtomicReference<UUID> who = new AtomicReference<>();
        boolean[] asked = {false};
        put(helper, far, who);
        helper.succeedWhen(() -> {
            helper.assertTrue(who.get() != null, "The land there is not loaded");
            var npc = helper.getLevel().getEntity(who.get());
            if (!asked[0]) {
                helper.assertTrue(npc == null, "still loaded there");
                asked[0] = true;
                run(p, "gtfar", "{'type':'stand','npc':'gtfar:one','pos':[1,0,0]}");
            }
            helper.assertTrue(npc != null, "has not come yet");
            helper.assertTrue(npc.position().distanceTo(p.position()) < 2, "is somewhere else: " + npc.position());
            npc.discard();
            p.server.getPlayerList().remove(p);
        });
    }

    /** Over and over: the computer may be busy with all the other tests. An error here would stop the whole server. */
    private static void put(GameTestHelper helper, Vec3 far, AtomicReference<UUID> who) {
        MceServices.get()
                .npcs()
                .reach()
                .then(List.of(new Reach.Spot(helper.getLevel(), far)), () -> {
                    if (!Reach.there(helper.getLevel(), far)) put(helper, far, who);
                    else who.set(npc(helper, "gtfar:one", far).getUUID());
                });
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void isElsewhereWithoutTheWay(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        Vec3 from = p.position();
        NpcEntity npc = npc(helper, "gtskip:one", helper.absoluteVec(new Vec3(3.5, 1, 3.5)));
        run(
                p,
                "gtskip",
                "{'type':'skip','pos':[2,0,0],'with':[{'npc':'gtskip:one'}],'all':false,'dark':0.5,'fade':0.2,"
                        + "'then':[{'type':'give','item':'minecraft:stick'}]}");
        helper.succeedWhen(() -> {
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "not there yet");
            helper.assertTrue(apart(p.position(), from.add(2, 0, 0)) < 0.6, "stands wrong: " + p.position() + ", before " + from);
            helper.assertTrue(apart(npc.position(), p.position()) < 4, "came along: " + npc.position());
            npc.discard();
            p.server.getPlayerList().remove(p);
        });
    }
}
