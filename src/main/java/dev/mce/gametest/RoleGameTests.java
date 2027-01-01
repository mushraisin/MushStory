package dev.mce.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.load.FileKind;
import dev.mce.data.model.Action;
import dev.mce.runtime.play.RoleBook;
import dev.mce.runtime.story.Actions;
import java.io.IOException;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The characters of the player (D257). */
@GameTestHolder("mce")
@PrefixGameTestTemplate(false)
public final class RoleGameTests {
    private RoleGameTests() {}

    private static void does(RemovalGameTests.Story s, String json) {
        var a = Action.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json.replace('\'', '"').replace("NS", s.ns()))).getOrThrow();
        Actions.run(s.p(), List.of(a), s.ns() + ":test");
    }

    /** Hidden, opened by the story, learns for points of a quest, and has it only while they are played. */
    @GameTest(template = "empty", batch = "roles", timeoutTicks = 1600)
    public static void aCharacterLearnsForThemselves(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtrole");
        var p = s.p();
        var id = s.id("smith");
        var me = s.id("me");
        s.save(FileKind.QUEST, "iron", "{'title':'mce.story.NS.iron','objectives':[{'id':'a','kind':'custom','text':'mce.story.NS.iron.a','event':'NS:never'}]}");
        s.save(FileKind.NPC, "smith", "{'name':'mce.story.NS.smith','model':{'kind':'player','skin':'minecraft:textures/entity/player/wide/kai.png'}}");
        s.save(
                FileKind.ROLE,
                "smith",
                "{'hero':'NS:smith','state':'hidden','tasks':[{'quest':'NS:iron','points':3}],'steps':["
                        + "{'id':'heart','name':'mce.story.NS.heart','cost':2,'gives':[{'what':'health','much':4}]}]}");
        s.save(FileKind.ROLE, "me", "{'steps':[{'id':'run','name':'mce.story.NS.run','gives':[{'what':'speed','much':10}]}]}");
        s.is(!RoleBook.open(p, id) && RoleBook.open(p, me), "the wrong ones are open at first");
        does(s, "{'type':'role','role':'NS:smith'}");
        helper.startSequence()
                .thenExecuteAfter(3, () -> {
                    s.is(RoleBook.open(p, id), "the story did not open them");
                    MceServices.get().quests().start(p, s.id("iron"));
                    MceServices.get().quests().complete(p, s.id("iron"));
                    s.is(RoleBook.level(p, "role_points", id.toString()) == 3, "no points for the quest");
                    does(s, "{'type':'role','role':'NS:smith','be':'learn','step':'heart'}");
                })
                .thenExecuteAfter(3, () -> {
                    s.is(RoleBook.level(p, "role_step", id + "/heart") == 1, "nothing is learned");
                    s.is(p.getMaxHealth() == 20, "somebody else has the hearts");
                    does(s, "{'type':'role','role':'NS:smith','be':'play'}");
                })
                .thenWaitUntil(() -> helper.assertTrue(p.getMaxHealth() == 28, "the hearts are not there: " + p.getMaxHealth()))
                .thenExecute(() -> does(s, "{'type':'role','role':'NS:me','be':'play'}"))
                .thenWaitUntil(() -> helper.assertTrue(p.getMaxHealth() == 20, "the hearts have stayed"))
                .thenExecute(() -> does(s, "{'type':'role','role':'NS:smith','be':'lock'}"))
                .thenExecuteAfter(3, () -> {
                    s.is(!RoleBook.open(p, id), "they are not locked");
                    try {
                        s.end();
                    } catch (IOException e) {
                        helper.fail(e.toString());
                    }
                })
                .thenSucceed();
    }

    private static void tells(RemovalGameTests.Story s, String json) {
        var o = JsonParser.parseString(json.replace('\'', '"')).getAsJsonObject();
        o.addProperty("name", "");
        MceServices.get().progress().own("growth").onDone(s.p(), o);
    }

    /** The skills of the player rest while somebody else is played: no gifts, and the bowl stays closed (D259). */
    @GameTest(template = "empty", batch = "roles_moth", timeoutTicks = 1600)
    public static void skillsAreNotForOtherCharacters(GameTestHelper helper) throws IOException {
        RemovalGameTests.Story s = RemovalGameTests.story(helper, "gtmoth");
        var p = s.p();
        s.save(FileKind.NPC, "smith", "{'name':'mce.story.NS.smith','model':{'kind':'player','skin':'minecraft:textures/entity/player/wide/kai.png'}}");
        s.save(FileKind.ROLE, "smith", "{'hero':'NS:smith'}");
        s.save(FileKind.ROLE, "me", "{'hero':'me'}");
        does(s, "{'type':'growth','skills':[{'id':'one','name':'mce.story.NS.one','holds':2,'gives':[{'kind':'courage','what':'health','much':2}]}]}");
        for (String m : List.of("first", "second")) does(s, "{'type':'moment','text':'mce.story.NS." + m + "','kind':'courage','after':0}");
        String first = "{'skill':'one','at':0,'memory':'mce.story.gtmoth.first'}", second = "{'skill':'one','at':1,'memory':'mce.story.gtmoth.second'}";
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    GrowGameTests.bowl(p);
                    tells(s, first);
                    s.is(p.getMaxHealth() == 24, "a memory gave nothing: " + p.getMaxHealth());
                    tells(s, "{'closed':true}");
                    does(s, "{'type':'role','role':'NS:smith','be':'play'}");
                })
                .thenWaitUntil(() -> helper.assertTrue(p.getMaxHealth() == 20, "somebody else has the skill: " + p.getMaxHealth()))
                .thenExecute(() -> {
                    GrowGameTests.bowl(p);
                    tells(s, second);
                    does(s, "{'type':'role','role':'NS:me','be':'play'}");
                })
                .thenWaitUntil(() -> helper.assertTrue(p.getMaxHealth() == 24, "the skill has not come back: " + p.getMaxHealth()))
                .thenExecute(() -> {
                    GrowGameTests.bowl(p);
                    tells(s, second);
                    s.is(p.getMaxHealth() == 28, "the bowl stays closed: " + p.getMaxHealth());
                    try {
                        s.end();
                    } catch (IOException e) {
                        helper.fail(e.toString());
                    }
                })
                .thenSucceed();
    }
}
