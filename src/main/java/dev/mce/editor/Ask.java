package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Aim;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** One thing the author is asked about a mechanic (D269): a card on the lane, and what answers it at the right and in the world. */
final class Ask {
    /**
     * A place in the world that is pulled with the mouse.
     *
     * @param moves null when it stays where it is
     * @param click what a click does, or null; {@code away} the right button
     */
    record Mark(Vec3 at, String words, int color, Consumer<Vec3> moves, Runnable click, Runnable away) {}

    final String key;
    final Icon icon;
    final int color;

    /** The answer as it is now. */
    Supplier<String> says = () -> "";

    Consumer<Card> card = c -> {};
    Supplier<Focus> focus = () -> Focus.HERE;
    Supplier<List<Mark>> marks = List::of;
    Consumer<SpotLines> lines = l -> {};
    /** A click in the picture, or null; what it does is told by {@code hint}. */
    Consumer<Aim> puts;

    Supplier<String> who = () -> "";
    Supplier<ItemStack> thing = () -> ItemStack.EMPTY;
    /** Not answered yet, and it does not work without. */
    Supplier<Boolean> lacks = () -> false;
    /** Fields shown as lines under the question. */
    Set<String> fields = Set.of();
    /** Of which part these fields are; without it of the whole action. */
    Supplier<String> root;

    Ask(String key, Icon icon, int color) {
        this.key = key;
        this.icon = icon;
        this.color = color;
    }

    Ask says(Supplier<String> says) {
        this.says = says;
        return this;
    }

    Ask card(Consumer<Card> card) {
        this.card = card;
        return this;
    }

    Ask focus(Supplier<Focus> focus) {
        this.focus = focus;
        return this;
    }

    Ask marks(Supplier<List<Mark>> marks) {
        this.marks = marks;
        return this;
    }

    Ask lines(Consumer<SpotLines> lines) {
        this.lines = lines;
        return this;
    }

    Ask puts(Consumer<Aim> puts) {
        this.puts = puts;
        return this;
    }

    Ask who(Supplier<String> who) {
        this.who = who;
        return this;
    }

    Ask thing(Supplier<ItemStack> thing) {
        this.thing = thing;
        return this;
    }

    Ask lacks(Supplier<Boolean> lacks) {
        this.lacks = lacks;
        return this;
    }

    Ask root(Supplier<String> root) {
        this.root = root;
        return this;
    }

    Ask fields(String... fields) {
        this.fields = Set.of(fields);
        return this;
    }
}
