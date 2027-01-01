package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.play.GrowPicture;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** A character of the player (D257): who it is, what they learn, their quests and talks, and when the story opens them. */
final class RolePlan extends Plan {
    private static final String WHO = "hero name about color room", OPEN = "state require shut", PLAYS = "plays anchor items health speed power doing can";

    RolePlan(StudioScreen on) {
        super(on);
    }

    private String hero() {
        return tree.doc.has("hero") ? Suggest.text(tree.doc, "hero") : "me";
    }

    private String called() {
        if (tree.doc.has("name")) return text(tree.doc, "name");
        return hero().equals("me") ? say("role.me") : name("npc", hero());
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> itself = cards(), steps = cards(), tasks = cards(), talks = cards(), open = cards(), later = cards(), plays = cards();
        String about = text(d, "about"), room = d.has("room") ? Suggest.text(d, "room") : "study";
        Block who = Block.own(Icon.NPC, GREEN, say("role.who"), called() + (about.isEmpty() ? "" : "\n" + about), WHO);
        itself.add(hero().equals("me") ? who : who.of(hero()));
        itself.add(Block.own(Icon.OPEN, GOLD, say("role.room"), big(EditorText.value("room", room)), "room color"));
        String price = d.has("price") ? Suggest.text(d, "price") : "points";
        List<JsonElement> all = list("steps");
        for (int i = 0; i < all.size(); i++) steps.add(step(all.get(i).getAsJsonObject(), i, price));
        steps.add(Block.empty(Icon.PLUS, say("role.step"), () -> on.list("steps")));
        steps.add(Block.own(Icon.GIVE, VIOLET, say("role.price"), big(EditorText.value("price", price)), "price"));
        all = list("tasks");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            tasks.add(Block.of(Icon.QUEST, GOLD, name("quest", Suggest.text(o, "quest")), under(o, 1), "tasks[" + i + "]"));
        }
        tasks.add(Block.empty(Icon.PLUS, say("role.task"), () -> on.list("tasks")));
        all = list("talks");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            String with = Suggest.text(o, "with"), words = text(o, "name");
            Block b = Block.of(Icon.TALK, BLUE, words.isEmpty() ? say("role.talk") : words, (with.isEmpty() ? "" : name("npc", with) + "\n") + under(o, 0), "talks[" + i + "]");
            talks.add(with.isEmpty() ? b : b.of(with));
        }
        talks.add(Block.empty(Icon.PLUS, say("role.talk"), () -> on.list("talks")));
        String state = d.has("state") ? Suggest.text(d, "state") : "open";
        open.add(Block.own(state.equals("open") ? Icon.CHECK : Icon.LOCK, GREEN, say("realm.state"), big(EditorText.value("state", state)) + (d.has("shut") ? "\n" + text(d, "shut") : ""), OPEN));
        if (d.has("require")) open.add(Block.own(Icon.BRANCH, VIOLET, say("role.if"), values.condition(d.get("require")), "require"));
        else open.add(Block.empty(Icon.BRANCH, say("realm.no_if"), () -> on.offer("require")));
        all = list("changes");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            String words = o.has("state") ? big(EditorText.value("state", Suggest.text(o, "state"))) : o.has("name") ? text(o, "name") : o.has("room") ? big(EditorText.value("room", Suggest.text(o, "room"))) : text(o, "about");
            later.add(Block.of(Icon.LOOP, GOLD, say("realm.change"), values.condition(o.get("require")) + (words.isEmpty() ? "" : "\n" + words), "changes[" + i + "]"));
        }
        later.add(Block.empty(Icon.PLUS, say("realm.change"), () -> element("changes", "change")));
        boolean may = !d.has("plays") || d.get("plays").getAsBoolean();
        plays.add(Block.own(Icon.PLAY, TEAL, say("role.plays"), body(may), PLAYS));
        return List.of(
                new Group(say("role.itself"), "", itself),
                new Group(say("role.steps"), "steps", steps),
                new Group(say("role.tasks"), "tasks", tasks),
                new Group(say("role.talks"), "talks", talks),
                new Group(say("role.open"), "", open),
                new Group(say("realm.later"), "changes", later),
                new Group(say("role.played"), "", plays));
    }

    private String body(boolean may) {
        List<String> out = new ArrayList<>();
        out.add(say(may ? "role.may" : "role.may_not"));
        for (String k : new String[] {"health", "speed", "power"})
            if (tree.doc.has(k)) out.add(I18n.get("mce.editor.key.role." + k) + ": " + Suggest.text(tree.doc, k));
        return String.join("\n", out);
    }

    /** What is under the name of a quest or a talk. */
    private String under(JsonObject o, int usual) {
        int points = o.has("points") ? o.get("points").getAsInt() : usual;
        String when = o.has("require") ? values.condition(o.get("require")) : "";
        return (points > 0 ? say("role.points", points) : "") + (when.isEmpty() ? "" : "\n" + when);
    }

    private Block step(JsonObject o, int i, String price) {
        List<String> gives = new ArrayList<>();
        if (o.get("gives") instanceof JsonArray a)
            for (JsonElement g : a) {
                JsonObject x = g.getAsJsonObject();
                gives.add(GrowPicture.gift(Suggest.text(x, "what"), x.has("much") ? x.get("much").getAsDouble() : 10));
            }
        String name = text(o, "name"), cost = say("role.cost." + price, o.has("cost") ? o.get("cost").getAsInt() : 1);
        int times = o.has("times") ? o.get("times").getAsInt() : 1;
        return Block.of(Icon.STAR, VIOLET, name.isEmpty() ? say("role.step") : name, String.join(", ", gives) + (gives.isEmpty() ? "" : "\n") + cost + (times > 1 ? ", " + say("role.times", times) : ""), "steps[" + i + "]")
                .shows(thing(o.has("item") ? Suggest.text(o, "item") : "minecraft:book"));
    }

    @Override
    void tiles(Card c) {
        c.tile(Icon.STAR, say("role.step"), false, () -> on.list("steps"));
        c.tile(Icon.QUEST, say("role.task"), false, () -> element("tasks", "role_task"));
        c.tile(Icon.TALK, say("role.talk"), false, () -> element("talks", "role_talk"));
        c.tile(Icon.LOOP, say("realm.change"), false, () -> element("changes", "change"));
        c.tile(Icon.BRANCH, say("event.if_short"), false, () -> on.offer("require"));
        c.tile(Icon.PLUS, say("more"), false, () -> on.fields());
    }

    @Override
    Focus focus(Block b) {
        if (b != null && b.path().matches("talks\\[\\d+]")) return person(Suggest.text(Form.row(tree, b.path()).value().getAsJsonObject(), "with"));
        return hero().equals("me") ? Focus.HERE : person(hero());
    }
}
