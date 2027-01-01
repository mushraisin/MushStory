package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Aim;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** An event from left to right: when it is, whether it may be, what happens (D232). */
final class EventPlan extends Plan {
    private static final String WHEN = "when does of count hour prompt shape anchor", OFTEN = "repeat cooldown";

    EventPlan(StudioScreen on) {
        super(on);
    }

    private String when() {
        return tree.doc.has("when") ? Suggest.text(tree.doc, "when") : "enter";
    }

    private Spots.Spot spot() {
        return tree.doc.has("shape") ? on.form.spots.spots.of(Form.row(tree, "shape")).orElse(null) : null;
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> when = cards(), only = cards(), does = cards();
        Spots.Spot s = spot();
        String what = when().equals("does") ? EditorText.value("does", Suggest.text(d, "does")) : EditorText.value("when", when());
        String more = d.has("of") ? values.text(Form.row(tree, "of")) : when().equals("hour") && d.has("hour") ? EditorText.clock(d.get("hour").getAsDouble()) : s == null ? "" : s.words();
        Block first = Block.own(Icon.TRIGGER, RED, say("event.when"), big(what) + (more.isEmpty() ? "" : "\n" + more), WHEN);
        ItemStack thing = s != null && s.block() != null ? Spots.thing(s.block()) : ItemStack.EMPTY;
        when.add(first.shows(thing));
        when.add(Block.own(Icon.LOOP, GOLD, say("event.often"), d.has("repeat") ? EditorText.value("repeat", Suggest.text(d, "repeat")) : say("event.once"), OFTEN));
        if (d.has("require")) only.add(Block.own(Icon.BRANCH, VIOLET, say("event.if"), values.condition(d.get("require")), "require"));
        else only.add(Block.empty(Icon.BRANCH, say("event.no_if"), () -> on.offer("require")));
        actions(does, "actions", BLUE);
        does.add(Block.empty(Icon.PLUS, say("event.does"), () -> acts("actions")));
        return List.of(
                new Group(say("event.begin"), "", when),
                new Group(say("event.only"), "", only),
                new Group(say("event.then"), "actions", does));
    }

    @Override
    void tiles(Card c) {
        c.tile(Icon.TRIGGER, say("event.when"), false, this::ask);
        c.tile(Icon.BRANCH, say("event.if_short"), false, () -> on.offer("require"));
        for (String[] k : new String[][] {{"scene", "SCENE"}, {"dialogue", "TALK"}, {"quest", "QUEST"}, {"give", "GIVE"}, {"message", "TEXT"}, {"travel", "TELEPORT"}})
            c.tile(Icon.valueOf(k[1]), say("does." + k[0]), false, () -> act("actions", k[0]));
        c.tile(Icon.COLLECT, say("does.fetch"), false, () -> act("actions", ErrandPieces.FETCH));
        c.tile(Icon.PLUS, say("more"), false, () -> acts("actions"));
    }

    /** Which event it is: the window with a picture of each. */
    private void ask() {
        on.form.enter();
        Minecraft.getInstance().setScreen(new WhenScreen(on, (when, does, name) -> {
            tree.history.remember(tree);
            tree.doc.remove("does");
            WhenScreen.put(tree, when, does, session.known);
            Minecraft.getInstance().setScreen(on);
            on.pick(Block.own(Icon.TRIGGER, 0, "", "", WHEN));
        }));
    }

    @Override
    Focus focus(Block b) {
        if (b != null && b.path().startsWith("actions")) {
            Focus f = action(Form.row(tree, b.path()).value().getAsJsonObject());
            if (f != Focus.HERE) return f;
        }
        Spots.Spot s = spot();
        if (s == null || !s.seen()) return Focus.HERE;
        return new Focus(s.middle(), s.area(), s.radius(), List.of());
    }

    private static boolean place(Block b) {
        return b != null && b.only().equals(WHEN);
    }

    @Override
    boolean blocks() {
        return Spots.block(tree.doc);
    }

    @Override
    String hint(Block b) {
        if (place(b) && tree.doc.has("shape")) return say(blocks() ? "hint.block" : "hint.zone");
        return b != null && b.path().startsWith("actions") && acting(b).has("pos") ? say("hint.reach") : "";
    }

    private JsonObject acting(Block b) {
        return Form.row(tree, b.path()).value().getAsJsonObject();
    }

    @Override
    void aimed(Block b, Aim a) {
        if (!place(b)) {
            write(acting(b), "pos", a.at());
            return;
        }
        Spots.Spot s = spot();
        on.form.spots.take(new SpotPick.Pick(a.block(), s != null && s.radius() > 0 ? s.radius() : 3));
    }
}
