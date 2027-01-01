package dev.mce.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.load.FileKind;
import dev.mce.runtime.authoring.AuthoringService;
import dev.mce.runtime.authoring.Removal;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcPlaces;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Deleting parts of a story and all of it (D210), and things handed over in person (D211). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class RemovalGameTests {
    private RemovalGameTests() {}

    /** A small story in the workspace: a character, its talk that starts a quest, and the quest. */
    record Story(GameTestHelper helper, String ns, ServerPlayer p) {
        ResourceLocation id(String path) {
            return ResourceLocation.fromNamespaceAndPath(ns, path);
        }

        MinecraftServer server() {
            return p.server;
        }

        StoryRegistry now() {
            return MceServices.get().stories().current();
        }

        Path file(String of) {
            return AuthoringService.project(server(), ns).resolve("data/" + ns + "/mce/" + of);
        }

        void save(FileKind kind, String path, String json) throws IOException {
            JsonObject doc = JsonParser.parseString("{'schemaVersion':1," + json.replace("NS", ns).substring(1))
                    .getAsJsonObject();
            Map<String, String> words = new HashMap<>();
            var keys = Pattern.compile("mce\\.story\\.[a-z.]+").matcher(doc.toString());
            while (keys.find()) words.put(keys.group(), path);
            var text = Map.of("en_us", words);
            var issues = MceServices.get().authoring().save(server(), id(path), kind, doc, text);
            is(issues.isEmpty(), path + " was not saved: " + issues);
        }

        void is(boolean ok, String why) {
            helper.assertTrue(ok, why);
        }

        long standing() {
            return NpcPlaces.list(server()).asList().stream()
                    .filter(e -> e.getAsJsonObject().get("id").getAsString().startsWith(ns + ":"))
                    .count();
        }

        void end() throws IOException {
            Removal.delete(p, "story", ns);
            server().getPlayerList().remove(p);
            Path all = AuthoringService.project(server(), ns).getParent().resolveSibling("workspace_backup");
            try (Stream<Path> dirs = Files.list(all)) {
                for (Path d : dirs.filter(f -> f.getFileName().toString().startsWith(ns + "-")).toList()) wipe(d);
            }
            wipe(all.resolve("deleted").resolve(ns));
        }

        private static void wipe(Path dir) throws IOException {
            if (!Files.exists(dir)) return;
            try (Stream<Path> all = Files.walk(dir)) {
                for (Path f : all.sorted(Comparator.reverseOrder()).toList()) Files.delete(f);
            }
        }
    }

    @SuppressWarnings("removal") // the only mock-player helper in 1.21.1
    static Story story(GameTestHelper helper, String ns) throws IOException {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        TestLand.under(p);
        Story s = new Story(helper, ns, p);
        s.save(FileKind.NPC, "kai", "{'name':'mce.story.NS.kai.text','model':{'kind':'player'}}");
        s.save(
                FileKind.QUEST,
                "wood",
                "{'title':'mce.story.NS.wood.text','sequential':true,'objectives':["
                        + "{'id':'a','kind':'give','text':'mce.story.NS.wood.a','npc':'NS:kai','item':'#minecraft:logs','count':3},"
                        + "{'id':'b','kind':'talk','text':'mce.story.NS.wood.b','npc':'NS:kai'}]}");
        s.save(
                FileKind.DIALOGUE,
                "talk",
                "{'entry':'q','nodes':[{'id':'q','type':'quest','quest':'NS:wood','action':'start','next':'end'},"
                        + "{'id':'end','type':'end'}]}");
        return s;
    }

    private static NpcEntity stand(Story s) {
        return MceServices.get()
                .npcs()
                .spawn(s.p.serverLevel(), s.id("kai"), s.p.position().add(0, 0, 1.5), 180);
    }

    @GameTest(template = "empty")
    public static void whatIsDeletedIsGoneAndComesBack(GameTestHelper helper) throws IOException {
        Story s = story(helper, "gterase");
        var quests = MceServices.get().quests();
        try {
            // the world of the tests is kept: one may stand there from the last time
            dev.mce.runtime.npc.NpcPlaces.clear(s.server(), id -> id.getNamespace().equals("gterase"));
            stand(s);
            quests.start(s.p, s.id("wood"));
            JsonObject uses = Removal.uses(s.p, "npc", "gterase:kai", key -> "");
            s.is(uses.get("own").getAsBoolean() && uses.get("stands").getAsInt() == 1, "asked: " + uses);
            s.is(uses.getAsJsonArray("uses").toString().contains("gterase:wood"), "the quest needs them: " + uses);
            uses = Removal.uses(s.p, "quest", "gterase:wood", key -> "");
            s.is(uses.getAsJsonArray("uses").size() == 1, "only the talk needs the quest: " + uses);

            String said = Removal.delete(s.p, "npc", "gterase:kai");
            s.is(said.equals("mce.editor.deleted:gterase:kai"), said);
            s.is(!s.now().npcs().containsKey(s.id("kai")), "the character is still in the story");
            s.is(s.standing() == 0, "the character still stands in the world");
            s.is(!Files.readString(s.file("lang/en_us.json")).contains("kai.text"), "its name stays in the words");
            Removal.undelete(s.p, "npc", "gterase:kai");
            s.is(s.now().npcs().containsKey(s.id("kai")), "the character did not come back");
            s.is(s.now().text("en_us", "mce.story.gterase.kai.text").equals("kai"), "its name did not come back");

            Removal.delete(s.p, "quest", "gterase:wood");
            s.is(quests.state(s.p.getUUID(), s.id("wood")).equals("not_started"), "somebody still has the quest");
            Removal.undelete(s.p, "quest", "gterase:wood");

            said = Removal.delete(s.p, "story", "gterase");
            s.is(said.equals("mce.editor.deleted:gterase"), said);
            s.is(!Files.exists(AuthoringService.project(s.server(), "gterase")), "the files are still there");
            s.is(s.now().quests().keySet().stream().noneMatch(i -> i.getNamespace().equals("gterase")), "quests stay");
            said = Removal.undelete(s.p, "story", "gterase");
            s.is(said.equals("mce.editor.undeleted:gterase"), said);
            s.is(s.now().dialogues().containsKey(s.id("talk")), "the story did not come back");
            s.is(Removal.undelete(s.p, "story", "gterase").startsWith("mce.editor.undelete_none"), "twice");
        } finally {
            s.end();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void thingsAreHandedOverInPerson(GameTestHelper helper) throws IOException {
        Story s = story(helper, "gtgive");
        var quests = MceServices.get().quests();
        var me = s.p.getUUID();
        var wood = s.id("wood");
        try {
            NpcEntity kai = stand(s);
            quests.start(s.p, wood);
            s.p.getInventory().add(new ItemStack(Items.OAK_LOG, 2));
            for (int i = 0; i < 20; i++) quests.tick(s.server());
            s.is(!quests.objectiveDone(me, wood, "a"), "done from afar");
            s.is(s.p.getInventory().countItem(Items.OAK_LOG) == 2, "taken from afar");
            s.is(quests.wants(s.p, s.id("kai")).equals(java.util.List.of("#minecraft:logs")), "nobody waits for it");

            s.p.getInventory().selected = 5; // an empty hand gives nothing
            s.p.interactOn(kai, InteractionHand.MAIN_HAND);
            s.is(quests.progress(me, wood).count("a") == 0, "given with an empty hand");
            s.p.getInventory().selected = 0;
            s.p.interactOn(kai, InteractionHand.MAIN_HAND);
            s.is(quests.progress(me, wood).count("a") == 2, "two are given: " + quests.progress(me, wood).count("a"));
            s.is(s.p.getInventory().countItem(Items.OAK_LOG) == 0, "two are gone from the bag");
            s.p.getInventory().add(new ItemStack(Items.BIRCH_LOG, 5));
            s.p.interactOn(kai, InteractionHand.MAIN_HAND);
            s.is(quests.objectiveDone(me, wood, "a"), "the third was not enough");
            s.is(s.p.getInventory().countItem(Items.BIRCH_LOG) == 4, "more was taken than needed");
        } finally {
            s.end();
        }
        helper.succeed();
    }

    /** "Talk to Kai" that comes up in a talk with Kai needs another talk. */
    @GameTest(template = "empty")
    public static void aTalkDoesNotFinishItsOwnGoal(GameTestHelper helper) throws IOException {
        Story s = story(helper, "gtown");
        var quests = MceServices.get().quests();
        var me = s.p.getUUID();
        try {
            s.save(
                    FileKind.QUEST,
                    "wood",
                    "{'title':'mce.story.NS.wood.text','objectives':["
                            + "{'id':'b','kind':'talk','text':'mce.story.NS.wood.b','npc':'NS:kai'}]}");
            s.save(
                    FileKind.DIALOGUE,
                    "talk",
                    "{'entry':'q','nodes':[{'id':'q','type':'quest','quest':'NS:wood','action':'start','next':'hi'},"
                            + "{'id':'hi','type':'line','speaker':'NS:kai','text':'mce.story.NS.talk.text','next':'end'},"
                            + "{'id':'end','type':'end'}]}");
            quests.onDialogueStarted(s.p, s.id("talk"));
            quests.start(s.p, s.id("wood"));
            quests.onDialogueCompleted(s.p, s.id("talk"));
            s.is(quests.state(me, s.id("wood")).equals("active"), "done by the talk that began it");
            quests.onDialogueStarted(s.p, s.id("talk"));
            quests.onDialogueCompleted(s.p, s.id("talk"));
            s.is(quests.state(me, s.id("wood")).equals("completed"), "another talk does not count");
        } finally {
            s.end();
        }
        helper.succeed();
    }
}
