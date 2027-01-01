package dev.mce.gametest;

import dev.mce.MceServices;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.Crossing;
import dev.mce.data.model.Crossing.How;
import dev.mce.runtime.play.Realms;
import dev.mce.runtime.scene.AnchorStore;
import java.io.IOException;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Worlds a player chooses at a gate (D233): the story opens, shuts and changes them, for each player apart. */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class RealmGameTests {
    private RealmGameTests() {}

    private static void say(ServerPlayer p, RemovalGameTests.Story s, String realm, How how, boolean all) {
        var progress = MceServices.get().progress();
        progress.own(p, new Crossing.Realm(s.id(realm), how, all), "realm " + s.id(realm));
        progress.own("realm").tick(p.server);
    }

    private static void end(RemovalGameTests.Story s, ServerPlayer... others) throws IOException {
        MceServices.get().progress().own("realm").clear();
        for (ServerPlayer p : others) p.server.getPlayerList().remove(p);
        s.end();
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "realms")
    public static void theStoryOpensAndShutsWorldsForEachPlayer(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtrealm");
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        try {
            s.save(FileKind.REALM, "isle", "{'name':'mce.story.NS.isle.text','state':'locked'}");
            s.save(
                    FileKind.REALM,
                    "gold",
                    "{'name':'mce.story.NS.gold.text','require':{'fn':'has_item','item':'minecraft:gold_ingot','count':1}}");
            s.is(!Realms.open(s.p(), s.id("isle")), "It is locked at first");
            say(s.p(), s, "isle", How.OPEN, false);
            s.is(Realms.open(s.p(), s.id("isle")), "The story has opened it");
            s.is(!Realms.open(other, s.id("isle")), "For the other player it is as it was");
            var part = MceServices.get().progress().own("realm");
            part.load(part.save());
            s.is(Realms.open(s.p(), s.id("isle")), "It stays so after a new start");
            say(s.p(), s, "isle", How.OPEN, true);
            part.tick(s.server());
            s.is(Realms.open(other, s.id("isle")), "Now for everybody");
            say(s.p(), s, "isle", How.HIDE, false);
            s.is(!Realms.open(s.p(), s.id("isle")), "Hidden");
            say(s.p(), s, "isle", How.USUAL, false);
            s.is(!Realms.open(s.p(), s.id("isle")), "As the document says");
            s.is(!Realms.open(s.p(), s.id("gold")), "Nothing in the pockets");
            s.p().getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT));
            s.is(Realms.open(s.p(), s.id("gold")), "What it needs is there");
        } finally {
            end(s, other);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "realms_go", timeoutTicks = 2400) // nobody here says that the picture is back
    public static void onceThereItIsKnown(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtrealmgo");
        ServerPlayer p = s.p();
        AnchorStore.get(p.server).put("gt_isle", new AnchorStore.Anchor(p.level().dimension(), p.getX(), p.getY(), p.getZ(), 0));
        s.save(FileKind.REALM, "isle", "{'name':'mce.story.NS.isle.text','anchor':'gt_isle'}");
        s.is(!Realms.seen(p.getUUID(), s.id("isle")), "Not there yet");
        say(p, s, "isle", How.GO, false);
        helper.succeedWhen(() -> {
            helper.assertTrue(Realms.seen(p.getUUID(), s.id("isle")), "Not there");
            try {
                end(s);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}
