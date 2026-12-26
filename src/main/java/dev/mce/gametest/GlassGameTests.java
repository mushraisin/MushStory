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

/** D113: what follows from looking into a mirror happens once, and only when the client says they have looked. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GlassGameTests {
    private GlassGameTests() {}

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void lookingIsAnsweredOnce(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var progress = MceServices.get().progress();
        var part = progress.own("glass");
        String json =
                "{\"type\":\"glass\",\"name\":\"gtglass\",\"then\":[{\"type\":\"give\",\"item\":\"minecraft:clock\"}]}";
        var glass = Action.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .getOrThrow();
        progress.own(p, (Own) glass, "gtglass:x");
        for (int i = 0; i < 50; i++) part.tick(p.server);
        JsonObject o = new JsonObject();
        o.addProperty("name", "gtglass");
        part.onDone(p, o);
        helper.assertTrue(p.getInventory().countItem(Items.CLOCK) == 0, "not looked yet");
        o.addProperty("looked", true);
        part.onDone(p, o);
        part.onDone(p, o);
        helper.assertTrue(p.getInventory().countItem(Items.CLOCK) == 1, "once");
        helper.succeed();
    }
}
