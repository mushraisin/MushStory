package dev.mce.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D273: what is noticed on a find happens at once and once; the rest only when it is clean. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UnearthGameTests {
    private UnearthGameTests() {}

    private static void say(ServerPlayer p, String what, Object value) {
        JsonObject o = new JsonObject();
        if (value instanceof Number n) o.addProperty(what, n);
        else o.addProperty(what, value.toString());
        MceServices.get().progress().own("unearth").onDone(p, o);
    }

    private static ServerPlayer begin(GameTestHelper helper, String end) {
        @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        String json = "{'type':'unearth','item':'minecraft:clock','tags':[{'at':[0.5,0.5],'do':[{'type':'give','item':'minecraft:stick'}]}],"
                + "'solved':[{'type':'give','item':'minecraft:apple'}]}";
        var what = Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        MceServices.get().progress().own(p, (Own) what, "gtunearth:x");
        for (int i : new int[] {0, 0, 7, -1}) say(p, "found", i); // a client may say anything
        say(p, "end", end);
        return p;
    }

    private static void ends(GameTestHelper helper, String end, int apples) {
        ServerPlayer p = begin(helper, end);
        helper.succeedWhen(() -> {
            helper.assertTrue(MceServices.get().progress().own("unearth").of(p.getUUID(), "") == null, "it goes on");
            helper.assertTrue(p.getInventory().countItem(Items.STICK) == 1, "a tag counts once");
            helper.assertTrue(p.getInventory().countItem(Items.APPLE) == apples, "apples: " + apples);
        });
    }

    @GameTest(template = "empty")
    public static void cleanIsSolved(GameTestHelper helper) {
        ends(helper, "SOLVED", 1);
    }

    @GameTest(template = "empty")
    public static void leftIsNotSolved(GameTestHelper helper) {
        ends(helper, "LEFT", 0);
    }
}
