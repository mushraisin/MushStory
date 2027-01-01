package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.client.Minecraft;

/** A world the player can choose (D233): what it is called, where it leads, when it is open and what changes there. */
final class RealmPlan extends Plan {
    private static final String WHO = "name about item color", WHERE = "anchor", OPEN = "state require shut";

    RealmPlan(StudioScreen on) {
        super(on);
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> itself = cards(), open = cards(), later = cards(), first = cards(), enter = cards();
        String about = text(d, "about");
        Block who = Block.own(Icon.WORLD, BLUE, say("realm.who"), text(d, "name") + (about.isEmpty() ? "" : "\n" + about), WHO);
        itself.add(d.has("item") ? who.shows(thing(Suggest.text(d, "item"))) : who);
        if (d.has("anchor")) itself.add(Block.own(Icon.REACH, TEAL, say("realm.where"), Places.called(session, Suggest.text(d, "anchor")), WHERE));
        else itself.add(Block.empty(Icon.REACH, say("realm.choose"), this::where));
        String state = d.has("state") ? Suggest.text(d, "state") : "open";
        open.add(Block.own(state.equals("open") ? Icon.CHECK : Icon.LOCK, GREEN, say("realm.state"), big(EditorText.value("state", state)) + (d.has("shut") ? "\n" + text(d, "shut") : ""), OPEN));
        if (d.has("require")) open.add(Block.own(Icon.BRANCH, VIOLET, say("realm.if"), values.condition(d.get("require")), "require"));
        else open.add(Block.empty(Icon.BRANCH, say("realm.no_if"), () -> on.offer("require")));
        List<JsonElement> all = list("changes");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            String words = o.has("name") ? text(o, "name") : o.has("state") ? big(EditorText.value("state", Suggest.text(o, "state"))) : o.has("anchor") ? Places.called(session, Suggest.text(o, "anchor")) : "";
            later.add(Block.of(Icon.LOOP, GOLD, say("realm.change"), values.condition(o.get("require")) + (words.isEmpty() ? "" : "\n" + words), "changes[" + i + "]"));
        }
        later.add(Block.empty(Icon.PLUS, say("realm.change"), () -> element("changes", "change")));
        actions(first, "first", RED);
        first.add(Block.empty(Icon.PLUS, say("event.does"), () -> acts("first")));
        actions(enter, "enter", BLUE);
        List<Block> rules = cards();
        rules.add(Block.own(Icon.KILL, RED, say("realm.dies"), WorldPieces.words(d, WorldPieces.DIES, "mce.editor.world.dies"), WorldPieces.DIES));
        rules.add(Block.own(Icon.OPEN, VIOLET, say("realm.void"), WorldPieces.words(d, WorldPieces.VOID, "mce.editor.world.void"), WorldPieces.VOID));
        rules.add(Block.own(Icon.REACH, TEAL, say("realm.comes"), WorldPieces.words(d, "comes", "mce.editor.world.comes.spawn"), "comes"));
        rules.add(Block.own(Icon.LOCK, GOLD, say("realm.may"), WorldPieces.words(d, WorldPieces.MAY, "mce.editor.world.may"), WorldPieces.MAY));
        enter.add(Block.empty(Icon.PLUS, say("event.does"), () -> acts("enter")));
        return List.of(
                new Group(say("realm.itself"), "", itself),
                new Group(say("realm.rules"), "", rules),
                new Group(say("realm.open"), "", open),
                new Group(say("realm.later"), "changes", later),
                new Group(say("realm.first"), "first", first),
                new Group(say("realm.enter"), "enter", enter));
    }

    /** One of the worlds, places and gates, or a new one. */
    private void where() {
        on.form.enter();
        Places.pick(on, session, "mce.editor.studio.realm.where", "", to -> {
            tree.history.remember(tree);
            tree.doc.addProperty("anchor", to);
            tree.dirty = true;
            Minecraft.getInstance().setScreen(on);
            on.pick(Block.own(Icon.REACH, TEAL, "", "", WHERE));
        });
    }

    @Override
    void tiles(Card c) {
        c.tile(Icon.REACH, say("realm.where_short"), false, this::where);
        c.tile(Icon.TELEPORT, say("realm.go"), false, () -> {
            if (tree.doc.has("anchor")) session.travel(Suggest.text(tree.doc, "anchor"), on);
            else where();
        });
        c.tile(Icon.BRANCH, say("event.if_short"), false, () -> on.offer("require"));
        c.tile(Icon.LOOP, say("realm.change"), false, () -> element("changes", "change"));
        c.tile(Icon.SCENE, say("realm.scene"), false, () -> act("first", "scene"));
        c.tile(Icon.PLUS, say("more"), false, () -> on.fields());
    }

    @Override
    Focus focus(Block b) {
        if (b != null && b.path().matches("(first|enter)\\[\\d+]")) {
            Focus f = action(Form.row(tree, b.path()).value().getAsJsonObject());
            if (f != Focus.HERE) return f;
        }
        return tree.doc.has("anchor") ? place(tree.doc, "pos", 0) : Focus.HERE;
    }
}
