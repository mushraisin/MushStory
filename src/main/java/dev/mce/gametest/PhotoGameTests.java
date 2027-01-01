package dev.mce.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What the camera has seen counts only when the player is near enough, and only once (D85, D173). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal") // the only mock-player helper in 1.21.1
public final class PhotoGameTests {
    private PhotoGameTests() {}

    private static void took(ServerPlayer p, String... ids) {
        JsonObject o = new JsonObject();
        JsonArray all = new JsonArray();
        for (String id : ids) all.add(id);
        o.add("ids", all);
        MceServices.get().progress().own("photo").onDone(p, o);
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void onlyWhatIsNearCounts(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        String give = "'do':[{'type':'give','item':'minecraft:apple'}]";
        Actions.run(
                p,
                List.of(Action.CODEC
                        .parse(
                                JsonOps.INSTANCE,
                                JsonParser.parseString("{'type':'photo','subjects':["
                                        + "{'id':'gt_near','text':'a','pos':[2,1,0]," + give + "},"
                                        + "{'id':'gt_far','text':'b','pos':[90,1,0]," + give + "}]}"))
                        .getOrThrow()),
                "gtphoto:test");
        helper.succeedWhen(() -> {
            took(p, "gt_far", "gt_near", "gt_none");
            took(p, "gt_near");
            helper.assertTrue(p.getInventory().countItem(Items.APPLE) > 0, "The near one is taken");
            helper.assertTrue(p.getInventory().countItem(Items.APPLE) == 1, "Only that one, and once");
            p.server.getPlayerList().remove(p);
        });
    }
}
