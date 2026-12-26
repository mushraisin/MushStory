package dev.mce.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.Lenses;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Things one looks through (D115). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class LensGameTests {
    private LensGameTests() {}

    private static ItemStack item(String path, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mce", path)), count);
    }

    private static JsonObject does(String what, boolean on) {
        JsonObject o = new JsonObject();
        o.addProperty("name", "mce:camcorder");
        o.addProperty(what, on);
        return o;
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void showsTheHiddenWhileItHasPower(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var progress = MceServices.get().progress();
        var all = progress.own("lens");
        ItemStack battery = item("battery", 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, item("camcorder", 1));
        p.getInventory().setItem(20, battery);
        Own what = (Own) Action.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString(
                                "{'type':'lens','item':'mce:camcorder','minutes':0.02,'fuel':'mce:battery','hidden':[{'npc':'gtlens:shape'}]}"))
                .getOrThrow();
        progress.own(p, what, "gtlens:a");
        all.tick(p.server);
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.setNpcId(ResourceLocation.parse("gtlens:shape"));
        helper.assertTrue(Lenses.hides(p, npc), "is seen without the camera");
        all.onDone(p, does("up", true));
        all.tick(p.server);
        helper.assertTrue(Lenses.looks(p.getUUID()), "the camera does not work");
        helper.assertFalse(Lenses.hides(p, npc), "is not seen through the camera");
        for (int i = 0; i < 30; i++) all.tick(p.server);
        helper.assertFalse(Lenses.looks(p.getUUID()), "never runs down");
        helper.assertTrue(Lenses.hides(p, npc), "is seen with an empty camera");
        all.onDone(p, does("fill", true));
        all.tick(p.server);
        helper.assertTrue(Lenses.looks(p.getUUID()), "does not work with a new battery");
        helper.assertTrue(battery.getCount() == 1, "takes no battery: " + battery.getCount());
        helper.succeed();
    }
}
