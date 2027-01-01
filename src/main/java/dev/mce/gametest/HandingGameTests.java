package dev.mce.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Own;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.OwnPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Things that go from hand to hand (D117). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class HandingGameTests {
    private HandingGameTests() {}

    private record Two(GameTestHelper helper, ServerPlayer p, NpcEntity npc) {
        void begin(String json) {
            MceServices.get()
                    .progress()
                    .own(
                            p,
                            (Own) Action.CODEC
                                    .parse(
                                            JsonOps.INSTANCE,
                                            JsonParser.parseString(json.replace(
                                                    "WHO", npc.npcId().get().toString())))
                                    .getOrThrow(),
                            "gthand:x");
        }

        /** The bodies of both move with it. */
        void go(OwnPart<?> part, int ticks) {
            for (int i = 0; i < ticks; i++) {
                MceServices.get().npcs().pairs().tick(p.server);
                part.tick(p.server);
            }
        }

        void does(OwnPart<?> part, String what, Object value, Item item) {
            JsonObject o = new JsonObject();
            o.addProperty("name", npc.npcId().get().toString());
            if (value instanceof Integer n) o.addProperty(what, n);
            else o.addProperty(what, true);
            if (item != null)
                o.addProperty("item", BuiltInRegistries.ITEM.getKey(item).toString());
            part.onDone(p, o);
        }

        /** The test itself, once the land is loaded and the character is seen. */
        void then(Runnable test) {
            helper.startSequence()
                    .thenWaitUntil(() -> helper.assertTrue(
                            MceServices.get().npcs().find(p, npc.npcId().get(), 8).isPresent(), "not seen yet"))
                    .thenExecute(test)
                    .thenSucceed();
        }

        int has(Item i) {
            return p.getInventory().countItem(i);
        }

        void is(int now, int should, String why) {
            helper.assertTrue(now == should, why + ": " + now);
        }
    }

    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    private static Two two(GameTestHelper helper, String who) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), helper.getLevel());
        npc.setNpcId(ResourceLocation.parse("gthand:" + who));
        npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.4, 180, 0);
        helper.getLevel().addFreshEntity(npc);
        return new Two(helper, p, npc);
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void isTakenFromTheHand(GameTestHelper helper) {
        Two t = two(helper, "gives");
        t.then(() -> {
            var part = MceServices.get().progress().own("offer");
            t.begin("{'type':'offer','npc':'WHO','item':'minecraft:clock','count':2,'must':true,"
                    + "'taken':[{'type':'give','item':'minecraft:stick'}]}");
            t.go(part, 3);
            helper.assertTrue(t.npc.getMainHandItem().is(Items.CLOCK), "holds it out");
            t.does(part, "refuse", true, null);
            t.go(part, 3);
            t.is(t.has(Items.CLOCK), 0, "too early");
            t.does(part, "take", true, null);
            t.go(part, 40);
            t.is(t.has(Items.CLOCK), 2, "clocks");
            helper.assertTrue(t.npc.getMainHandItem().isEmpty(), "still in the hand of the other one");
            t.is(t.has(Items.STICK), 0, "the player still looks at it");
            t.does(part, "seen", true, null);
            t.go(part, 2);
            t.is(t.has(Items.STICK), 1, "what comes after it");
            t.npc.discard();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void answersByWhatIsGiven(GameTestHelper helper) {
        Two t = two(helper, "asks");
        t.then(() -> {
            var part = MceServices.get().progress().own("ask");
            t.p.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 7));
            t.p.getInventory().setItem(1, new ItemStack(Items.COMPASS));
            t.p.getInventory().setItem(2, new ItemStack(Items.DIRT));
            t.begin(
                    "{'type':'ask','npc':'WHO','all':true,'wants':["
                            + "{'item':'minecraft:iron_ingot','count':5,'do':[{'type':'give','item':'minecraft:stick'}]},"
                            + "{'item':'minecraft:compass','keep':true,'do':[{'type':'give','item':'minecraft:bone'}]}],"
                            + "'other':[{'type':'give','item':'minecraft:string'}],'then':[{'type':'give','item':'minecraft:clock'}]}");
            t.go(part, 3);
            t.does(part, "give", 2, Items.DIRT);
            t.go(part, 40);
            t.is(t.has(Items.DIRT), 1, "nobody wants dirt");
            t.is(t.has(Items.STRING), 1, "says so");
            t.does(part, "give", 0, Items.DIRT); // another thing lies there now
            t.go(part, 40);
            t.is(t.has(Items.IRON_INGOT), 7, "not what the player has seen");
            t.does(part, "give", 0, Items.IRON_INGOT);
            t.go(part, 80);
            t.is(t.has(Items.IRON_INGOT), 2, "iron left");
            t.is(t.has(Items.STICK), 1, "for the iron");
            t.is(t.has(Items.CLOCK), 0, "asks for more");
            t.does(part, "give", 1, Items.COMPASS);
            t.go(part, 120);
            t.is(t.has(Items.COMPASS), 1, "only shown");
            t.is(t.has(Items.BONE), 1, "for the compass");
            t.is(t.has(Items.CLOCK), 1, "all is there");
            t.npc.discard();
        });
    }
}
