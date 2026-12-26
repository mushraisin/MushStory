package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Buttons in a row, each as wide as its words need. */
final class Row {
    private Row() {}

    record Does(String key, Icon icon, Runnable run) {}

    /** What is left of the room is shared. */
    static List<UiButton> of(Font font, List<Does> all, int left, int right, int y, int high) {
        int need = all.stream().mapToInt(d -> font.width(I18n.get(d.key)) + 24).sum();
        int spare = (right - left - 3 * (all.size() - 1) - need) / all.size(), x = left;
        List<UiButton> out = new ArrayList<>();
        for (Does d : all) {
            int w = font.width(I18n.get(d.key)) + 24 + spare;
            if (d == all.get(all.size() - 1)) w = right - x;
            out.add(new UiButton(Component.translatable(d.key), x, y, w, high, d.run).icon(d.icon));
            x += w + 3;
        }
        return out;
    }
}
