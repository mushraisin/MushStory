package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/** The buttons along the bottom of a screen, all as wide as each other. */
final class BarRow {
    private record Item(String name, Icon icon, Runnable does) {}

    private final String prefix;
    private final List<Item> items = new ArrayList<>();

    /** {@code prefix}: the translation keys of the names without their last part. */
    BarRow(String prefix) {
        this.prefix = prefix;
    }

    BarRow add(String name, Icon icon, Runnable does) {
        items.add(new Item(name, icon, does));
        return this;
    }

    /** Makes the buttons over {@code width} from {@code x} and hands each to the screen. */
    List<UiButton> put(int x, int y, int width, Consumer<UiButton> to) {
        List<UiButton> out = new ArrayList<>();
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int all = 0, n = items.size();
        for (Item i : items) all += font.width(Component.translatable(prefix + i.name)) + Icon.SIZE + 9;
        boolean fits = all <= width; // each as wide as its words, or all the same with pictures for the long ones
        for (Item i : items) {
            Component name = Component.translatable(prefix + i.name);
            int w = fits ? font.width(name) + Icon.SIZE + 9 + (width - all) / n : width / n;
            UiButton b = new UiButton(name, x, y, w - 2, 18, i.does).icon(i.icon);
            x += w;
            out.add(b);
            to.accept(b);
        }
        return out;
    }
}
