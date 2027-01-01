package dev.mce.client.dialogue;

import dev.mce.client.ui.Game;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** What has been said so far, the newest at the bottom. */
final class TalkPast {
    private TalkPast() {}

    static void draw(
            GuiGraphics g, Font font, List<ClientDialogue.Entry> entries, int x0, int x1, int top, int bottom, int w) {
        int pad = DialogueScreen.PAD, left = x0 + DialogueScreen.SIDE;
        Game.panel(g, x0, top, x1, bottom);
        Game.words(g, font, Component.translatable("mce.dialogue.history"), left, top + pad, Game.gold());
        Game.rule(g, left, left + w / 2, top + pad + 10, Game.line(), 1);
        int y = bottom - pad;
        for (int i = entries.size() - 1; i >= 0; i--) {
            ClientDialogue.Entry e = entries.get(i);
            String prefix = e.speaker().isEmpty() ? "" : e.speaker() + ": ";
            List<FormattedCharSequence> rows = font.split(Component.literal(prefix + e.text()), w);
            y -= rows.size() * (font.lineHeight + 1) + 3;
            if (y < top + pad + 14) break;
            int ry = y;
            for (FormattedCharSequence row : rows) {
                Game.words(g, font, row, left, ry, Game.text());
                ry += font.lineHeight + 1;
            }
        }
    }
}
