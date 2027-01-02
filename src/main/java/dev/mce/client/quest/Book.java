package dev.mce.client.quest;

import dev.mce.client.story.StoryKit;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Sign;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The journal as an open book (D92): two pages of the same size, bookmarks above. A style without a book shows its
 * window with a line in the middle.
 *
 * @param x where words begin on the left page
 * @param right where they begin on the right page
 * @param wide how much room a page has
 */
record Book(int x, int right, int wide, int top, int bottom) {
    private static final int HALF = 216, COVER = 11, EDGE = 14, ABOVE = 19, BELOW = 8;
    private static final int TAB = 84;

    static Book of(Screen s) {
        int cx = s.width / 2, half = Math.min(HALF, cx - 6), in = COVER + EDGE;
        return new Book(
                cx - half + in,
                cx + EDGE,
                half - in - EDGE,
                ABOVE + COVER + EDGE - 2,
                s.height - BELOW - COVER - EDGE + 2);
    }

    boolean onLeft(double mx, double my) {
        return mx >= x - 4 && mx < x + wide && my >= top && my < bottom;
    }

    boolean onRight(double mx, double my) {
        return mx >= right - 4 && mx < right + wide && my >= top && my < bottom;
    }

    static void draw(GuiGraphics g, Screen s) {
        int cx = s.width / 2, half = Math.min(HALF, cx - 6), x0 = cx - half, x1 = cx + half, y1 = s.height - BELOW;
        if (!Game.part(g, "book", x0, ABOVE, x1, y1, 1)) {
            Game.panel(g, x0, ABOVE, x1, y1);
            for (int y = ABOVE + 20; y < y1 - 20; y++) g.fill(cx, y, cx + 1, y + 1, Game.line());
            Game.diamond(g, cx, (ABOVE + y1) / 2, 3, Game.gold(), 1);
            return;
        }
        int in = COVER - 2;
        Game.part(g, "page", x0 + in, ABOVE + in, cx, y1 - in, 1);
        Game.part(g, "page", cx, ABOVE + in, x1 - in, y1 - in, 1);
        for (int i = 0; i < 7; i++) { // the pages bend into the spine
            int c = (0x70 - i * 0x10) << 24 | 0x3A1420;
            g.fill(cx - i - 1, ABOVE + in + 2, cx - i, y1 - in - 2, c);
            g.fill(cx + i, ABOVE + in + 2, cx + i + 1, y1 - in - 2, c);
        }
    }

    /** The parts of the journal; all of them show the bookmarks in the same place. */
    static List<GameButton> tabs(Screen of, ClientQuests quests, StoryKit kit, int now) {
        Minecraft mc = Minecraft.getInstance();
        String[] names = {"tasks", "notes", "story", "folks"};
        Sign[] signs = {Sign.QUEST, Sign.NOTE, Sign.STAR, Sign.NPC};
        List<GameButton> out = new ArrayList<>();
        int x = of.width / 2 - Math.min(HALF, of.width / 2 - 6) + 20;
        int many = kit.folks().isEmpty() && now != 3 ? 3 : 4;
        for (int i = 0; i < many; i++) {
            int to = i;
            Component name = Component.translatable("mce.quest.tab." + names[i]);
            out.add(new GameButton(name, x + i * (TAB + 4), ABOVE - 15, TAB, 16, () -> {
                        if (to == now) return;
                        mc.setScreen(
                                to == 0
                                        ? new JournalScreen(quests, kit)
                                        : to == 1
                                                ? new NotesScreen(quests, kit)
                                                : to == 2 ? new ProgressScreen(quests, kit) : new FolksScreen(quests, kit));
                    })
                    .tab()
                    .sign(signs[i])
                    .picked(i == now));
        }
        return out;
    }
}
