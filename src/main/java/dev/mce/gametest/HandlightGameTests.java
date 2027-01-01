package dev.mce.gametest;

import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.MceServices;
import dev.mce.data.model.Bag;
import dev.mce.data.model.Handlight;
import dev.mce.runtime.bag.BagRules;
import dev.mce.runtime.play.Handlights;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** D111: a light runs down, is filled again from the bag, and any item can be one. */
@GameTestHolder(MceMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandlightGameTests {
    private static final String STORY = "gt:hands";

    private HandlightGameTests() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mce", path);
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(id(path));
    }

    private static Handlight lasts(ResourceLocation item, double minutes, Optional<ResourceLocation> fuel) {
        return new Handlight(
                true,
                item,
                Optional.empty(),
                Optional.of(minutes),
                fuel,
                Optional.empty(),
                Optional.empty(),
                Optional.of(Handlight.Weak.NOTHING),
                List.of());
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void runsDownAndIsFilled(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var progress = MceServices.get().progress();
        var lights = progress.own("handlight");
        ItemStack light = new ItemStack(item("flashlight"));
        p.setItemInHand(InteractionHand.MAIN_HAND, light);
        progress.own(p, lasts(id("flashlight"), 0.02, Optional.empty()), STORY); // 24 ticks
        lights.tick(p.server);
        helper.assertFalse(Handlights.shines(p.getUUID()), "shines before it is turned on");
        light.use(p.level(), p, InteractionHand.MAIN_HAND);
        lights.tick(p.server);
        helper.assertTrue(Handlights.shines(p.getUUID()), "cannot be turned on");
        for (int i = 0; i < 30; i++) lights.tick(p.server);
        helper.assertFalse(Handlights.shines(p.getUUID()), "never runs down");
        light.use(p.level(), p, InteractionHand.MAIN_HAND);
        lights.tick(p.server);
        helper.assertFalse(Handlights.shines(p.getUUID()), "shines without a battery");
        ItemStack more = new ItemStack(item("battery"), 2);
        p.getInventory().setItem(20, more);
        light.use(p.level(), p, InteractionHand.MAIN_HAND);
        lights.tick(p.server);
        helper.assertTrue(Handlights.shines(p.getUUID()), "does not shine with a new battery");
        helper.assertTrue(more.getCount() == 1, "takes no battery: " + more.getCount());
        lights.onDone(p, new JsonObject()); // nothing is wrong with it: a blow changes nothing
        helper.assertTrue(Handlights.shines(p.getUUID()), "a blow turns it off");
        helper.succeed();
    }

    @GameTest(template = "empty")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void anyItemIsUsedUp(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var progress = MceServices.get().progress();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH, 2));
        progress.own(p, lasts(BuiltInRegistries.ITEM.getKey(Items.TORCH), 0.01, Optional.empty()), STORY);
        for (int i = 0; i < 14; i++) progress.own("handlight").tick(p.server);
        helper.assertTrue(
                p.getOffhandItem().getCount() == 1,
                "one torch should be left: " + p.getOffhandItem().getCount());
        helper.assertTrue(Handlights.shines(p.getUUID()), "the second torch does not shine");
        helper.succeed();
    }

    /** On the belt a lantern burns by itself where there is no light, and goes out beside another one (D175). */
    @GameTest(template = "lead", timeoutTicks = 2400, batch = "belt_lamp")
    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    public static void onTheBeltOnlyInTheDark(GameTestHelper helper) {
        for (BlockPos at : BlockPos.betweenClosed(1, 0, 0, 4, 3, 3)) {
            boolean in = at.getX() > 1 && at.getX() < 4 && at.getY() > 0 && at.getY() < 3 && at.getZ() > 0 && at.getZ() < 3;
            if (!in) helper.setBlock(at, Blocks.STONE);
        }
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 1, 1.5)));
        BagRules.begin(p, new Bag(true, 5, 3));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item("traveller_belt")));
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        p.getInventory().setItem(6, new ItemStack(Items.LANTERN)); // the ring for a light
        int[] stage = {0};
        helper.onEachTick(() -> {
            Handlights.tick(p);
            MceServices.get().progress().own("handlight").tick(p.server);
        });
        helper.succeedWhen(() -> {
            int light = helper.getLevel().getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition()));
            boolean burns = Handlights.shines(p.getUUID());
            if (stage[0] == 0) {
                helper.assertTrue(burns && light < 5, "it does not burn in the dark, light " + light);
                helper.setBlock(3, 1, 2, Blocks.GLOWSTONE);
                stage[0] = 1;
            }
            if (stage[0] == 1) {
                helper.assertTrue(!burns && light > 8, "it burns where it is light, " + light);
                BagRules.begin(p, new Bag(true, 5, 3, List.of(), List.of(), 3, List.of(), Bag.Lamp.ALWAYS));
                stage[0] = 2;
            }
            helper.assertTrue(burns, "an author wants it to burn always");
            p.server.getPlayerList().remove(p);
        });
    }
}
