package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Aim;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

/** A quest from who gives it to what comes after it (D232). */
final class QuestPlan extends Plan {
    private static final String GOALS = "objectives";

    QuestPlan(StudioScreen on) {
        super(on);
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Group> out = new ArrayList<>();
        List<Block> begin = cards(), goals = cards(), gifts = cards(), after = cards(), fails = cards();
        String about = text(d, "description");
        begin.add(Block.own(Icon.QUEST, GOLD, say("quest.itself"), text(d, "title") + (about.isBlank() ? "" : "\n" + about), "title description scope sequential"));
        if (d.has("giver")) {
            String who = Suggest.text(d, "giver");
            begin.add(Block.own(Icon.NPC, GREEN, say("quest.giver"), name("npc", who), "giver").of(who));
        } else begin.add(Block.empty(Icon.NPC, say("quest.giver"), () -> on.offer("giver")));
        List<JsonElement> all = list(GOALS);
        for (int i = 0; i < all.size(); i++) goals.add(goal(all.get(i).getAsJsonObject(), i));
        goals.add(Block.empty(Icon.PLUS, say("quest.goal"), () -> on.list(GOALS)));
        List<JsonElement> gives = list("rewards");
        for (int i = 0; i < gives.size(); i++) {
            JsonObject r = gives.get(i).getAsJsonObject();
            String path = "rewards[" + i + "]", item = Suggest.text(r, "item");
            Block b = Block.of(Icon.GIVE, VIOLET, big(FormWords.piece(Pieces.context(tree, path, r), i)), item.isEmpty() ? values.gist(r, path) : name("item", item) + " x" + (r.has("count") ? r.get("count").getAsInt() : 1), path);
            gifts.add(item.isEmpty() ? b : b.shows(thing(item)));
        }
        gifts.add(Block.empty(Icon.GIVE, say("quest.reward"), () -> on.list("rewards")));
        actions(after, "onComplete", BLUE);
        if (d.has("next")) after.add(Block.own(Icon.QUEST, GOLD, say("quest.next"), name("quest", Suggest.text(d, "next")), "next"));
        after.add(Block.empty(Icon.PLUS, say("quest.after"), () -> acts("onComplete")));
        out.add(new Group(say("quest.begin"), "", begin));
        out.add(new Group(say(d.has("sequential") && !d.get("sequential").getAsBoolean() ? "quest.goals_any" : "quest.goals"), GOALS, goals));
        out.add(new Group(say("quest.rewards"), "rewards", gifts));
        out.add(new Group(say("quest.then"), "onComplete", after));
        if (d.has("failIf") || d.has("onFail")) {
            if (d.has("failIf")) fails.add(Block.own(Icon.BRANCH, RED, say("quest.fail_if"), values.condition(d.get("failIf")), "failIf"));
            actions(fails, "onFail", RED);
            fails.add(Block.empty(Icon.PLUS, say("quest.fail_does"), () -> acts("onFail")));
            out.add(new Group(say("quest.fails"), "onFail", fails));
        }
        return out;
    }

    private Block goal(JsonObject o, int i) {
        String kind = Suggest.text(o, "kind"), path = GOALS + "[" + i + "]", words = text(o, "text");
        Icon icon = Icon.of(kind, switch (kind) {
            case "give" -> Icon.GIVE;
            case "flag" -> Icon.WAIT;
            case "think" -> Icon.PENCIL;
            default -> Icon.GOAL;
        });
        Block b = Block.of(icon, TEAL, (i + 1) + ". " + say("goal." + kind), words.isBlank() ? values.gist(o, path) : words, path);
        return switch (kind) {
            case "talk" -> b.of(Suggest.text(o, "npc"));
            case "give", "collect" -> b.shows(item(Suggest.text(o, "item")));
            case "kill" -> b.shows(egg(Suggest.text(o, "entity")));
            default -> b;
        };
    }

    private static ItemStack item(String id) {
        if (!id.startsWith("#")) return thing(id);
        ResourceLocation tag = ResourceLocation.tryParse(id.substring(1));
        return tag == null
                ? ItemStack.EMPTY
                : BuiltInRegistries.ITEM
                        .getTag(net.minecraft.tags.ItemTags.create(tag))
                        .filter(t -> t.size() > 0)
                        .map(t -> new ItemStack(t.get(0)))
                        .orElse(ItemStack.EMPTY);
    }

    private static ItemStack egg(String id) {
        ResourceLocation is = ResourceLocation.tryParse(id.startsWith("#") ? "" : id);
        var egg = is == null ? null : SpawnEggItem.byId(BuiltInRegistries.ENTITY_TYPE.get(is));
        return egg == null ? ItemStack.EMPTY : new ItemStack(egg);
    }

    @Override
    void tiles(Card c) {
        for (String k : new String[] {"talk", "reach", "give", "collect", "kill", "flag", "think"}) {
            Icon icon = Icon.of(k, k.equals("give") ? Icon.GIVE : k.equals("flag") ? Icon.WAIT : k.equals("think") ? Icon.PENCIL : Icon.GOAL);
            c.tile(icon, say("goal." + k), false, () -> element(GOALS, k));
        }
        c.tile(Icon.STAR, say("quest.reward"), false, () -> on.list("rewards"));
        c.tile(Icon.TALK, say("quest.dialogue"), false, () -> act("onComplete", "dialogue"));
        c.tile(Icon.PLUS, say("more"), false, () -> on.fields());
    }

    private JsonObject picked(Block b) {
        return b != null && b.path().startsWith(GOALS) ? Form.row(tree, b.path()).value().getAsJsonObject() : null;
    }

    @Override
    Focus focus(Block b) {
        if (b == null) return Focus.HERE;
        JsonObject o = picked(b);
        if (o != null)
            return o.has("npc") ? person(Suggest.text(o, "npc")) : o.has("pos") ? place(o, "pos", o.has("radius") ? o.get("radius").getAsDouble() : 3) : Focus.HERE;
        if (b.path().startsWith("on")) return action(Form.row(tree, b.path()).value().getAsJsonObject());
        return person(Suggest.text(tree.doc, "giver"));
    }

    @Override
    String hint(Block b) {
        JsonObject o = picked(b);
        return o != null && Suggest.text(o, "kind").equals("reach") ? say("hint.reach") : "";
    }

    @Override
    void aimed(Block b, Aim a) {
        write(picked(b), "pos", a.at());
    }
}
