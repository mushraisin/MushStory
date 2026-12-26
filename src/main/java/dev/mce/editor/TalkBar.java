package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** The buttons below the page of a talk: what comes after a row, and what happens at a word. */
final class TalkBar {
    private final TalkScreen on;
    private final TalkHand hand;
    private final SuggestBox box;
    private final List<UiButton> deeds = new ArrayList<>();
    private UiButton test, open, other, graph, slot, world;

    TalkBar(TalkScreen on, TalkHand hand, SuggestBox box) {
        this.on = on;
        this.hand = hand;
        this.box = box;
    }

    void put(Font font, int right, int width, int height, Consumer<UiButton> add) {
        List<Row.Does> all = new ArrayList<>();
        for (String part : new String[] {"line", "act", "wait", "until", "choice", "scene"}) {
            JsonObject n = new JsonObject();
            n.addProperty("type", part);
            Runnable does = part.equals("act") ? on.where::all : () -> hand.add(part);
            all.add(new Row.Does("mce.editor.talk." + part, NodeWords.icon(n), does));
        }
        all.add(0, new Row.Does("mce.editor.talk.step", Icon.WALK, hand::step));
        all.add(new Row.Does("mce.editor.talk.more_parts", Icon.PLUS, () -> hand.offer(hand.picked)));
        all.add(new Row.Does("mce.editor.test_here", Icon.PLAY, on::test));
        all.add(new Row.Does("mce.editor.save", Icon.SAVE, on::save));
        all.add(new Row.Does("mce.editor.next", Icon.REACH, () -> WhatNext.show(on, on.session, on.saver, on.tree, on.locale)));
        all.add(new Row.Does("gui.back", Icon.BACK, on::onClose));
        List<UiButton> made = Row.of(font, all, 6, width - 6, height - 22, 18);
        made.forEach(add);
        test = made.get(8);
        graph = small("graph", Icon.BRANCH, right + 4, height - 42, 86, on::graph);
        add.accept(graph);
        slot = small("slot", Icon.PLUS, right + 4, height - 42, 86, () -> {
            box.near(right - 60, height - 46);
            box.open(SlotPick.of(on.session.known, on.tree.ns), o -> hand.slot(o.value()));
        });
        add.accept(slot);
        open = small("open", Icon.REACH, right + 94, height - 42, width - 100 - right, on::open);
        add.accept(open);
        other = small("other", Icon.BRANCH, right + 94, height - 42, width - 100 - right, hand::other);
        add.accept(other);
        world = small("world", Icon.EYE, width - 72, height - 64, 64, () -> on.stage.show());
        add.accept(world);
        deeds(font, right, height);
        deeds.forEach(add);
    }

    private static UiButton small(String what, Icon icon, int x, int y, int w, Runnable does) {
        return new UiButton(Component.translatable("mce.editor.talk." + what), x, y, w, 16, does).icon(icon);
    }

    /** The usual things at hand, the rest in a list. */
    private void deeds(Font font, int right, int height) {
        deeds.clear();
        List<Row.Does> all = new ArrayList<>();
        for (Piece p : CuePieces.ALL.subList(0, 6)) {
            JsonObject cue = new JsonObject();
            cue.addProperty("act", p.name());
            all.add(new Row.Does("mce.editor.deed." + p.name(), TalkWords.icon(cue), () -> on.where.deed(p.name())));
        }
        all.add(new Row.Does("mce.editor.deed.thing", Icon.GIVE, () -> on.where.deed("give")));
        all.add(new Row.Does("mce.editor.deed.more", Icon.PLUS, () -> {
            box.near(right - 120, height - 46);
            box.open(CuePieces.ALL.stream().map(EditorText::option).toList(), o -> on.where.deed(CuePieces.ALL.stream()
                    .filter(p -> EditorText.option(p).equals(o))
                    .findFirst()
                    .orElseThrow()
                    .name()));
        }));
        deeds.addAll(Row.of(font, all, 100, right, height - 42, 16));
    }

    /** A name or a number can be put in while something is written. */
    void writing() {
        slot.visible = hand.ink != null;
        graph.visible = !slot.visible;
        world.visible = on.stage != null && !on.stage.shown();
    }

    /** Only what can be done with the picked row is there. */
    void picked(boolean acts) {
        test.setMessage(Component.translatable(hand.from().isEmpty() ? "mce.editor.test" : "mce.editor.test_here"));
        deeds.forEach(b -> b.visible = acts);
        writing();
        open.visible = hand.opens() != null;
        other.visible = hand.laid() != null && hand.laid().said();
    }
}
