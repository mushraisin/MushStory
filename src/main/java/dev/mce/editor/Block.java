package dev.mce.editor;

import dev.mce.client.ui.Icon;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * One thing a document is made of, as a card on the lane of its studio (D232).
 *
 * @param head what it is, {@code words} what it says or does
 * @param who a character whose face is shown on it, or ""
 * @param path the part of the document it is about, "" when it is some of its own fields
 * @param only those fields, or ""
 * @param does for a place that is still empty: fills it; null for what is there
 */
record Block(Icon icon, int color, String head, String words, ItemStack thing, String who, String path, String only, Runnable does) {
    /** Cards that belong together, with their name above them. @param list what they can be moved in, or "" */
    record Group(String title, String list, List<Block> blocks) {}

    static Block of(Icon icon, int color, String head, String words, String path) {
        return new Block(icon, color, head, words, ItemStack.EMPTY, "", path, "", null);
    }

    /** Some fields of the document itself. */
    static Block own(Icon icon, int color, String head, String words, String only) {
        return new Block(icon, color, head, words, ItemStack.EMPTY, "", "", only, null);
    }

    static Block empty(Icon icon, String words, Runnable does) {
        return new Block(icon, 0, words, "", ItemStack.EMPTY, "", "", "", does);
    }

    Block shows(ItemStack thing) {
        return new Block(icon, color, head, words, thing, who, path, only, does);
    }

    Block of(String who) {
        return new Block(icon, color, head, words, thing, who, path, only, does);
    }

    boolean empty() {
        return does != null;
    }

    boolean same(Block b) {
        return b != null && !empty() && !b.empty() && path.equals(b.path) && only.equals(b.only);
    }

    /** Which of its list it is, or -1. */
    int index() {
        return path.endsWith("]") ? Integer.parseInt(path.substring(path.lastIndexOf('[') + 1, path.length() - 1)) : -1;
    }

    String list() {
        return path.endsWith("]") ? path.substring(0, path.lastIndexOf('[')) : "";
    }
}
