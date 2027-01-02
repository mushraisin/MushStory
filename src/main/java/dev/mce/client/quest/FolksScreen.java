package dev.mce.client.quest;

import dev.mce.client.dialogue.Faces;
import dev.mce.client.play.FolksView.Folk;
import dev.mce.client.story.StoryKit;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Pennant;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The part of the journal about characters who belong together (D281): what they think of the player. */
final class FolksScreen extends Screen implements Aside {
    private static final int ROW = Pennant.HIGH + 8;

    private final ClientQuests quests;
    private final StoryKit kit;
    private int selected, scroll;

    FolksScreen(ClientQuests quests, StoryKit kit) {
        super(Component.translatable("mce.quest.journal"));
        this.quests = quests;
        this.kit = kit;
    }

    @Override
    protected void init() {
        Book.tabs(this, quests, kit, 3).forEach(this::addRenderableWidget);
    }

    private int fits(Book b) {
        return Math.max(1, (b.bottom() - b.top()) / ROW);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        List<Folk> all = kit.folks();
        Book b = Book.of(this);
        if (all.isEmpty()) {
            Game.words(g, font, Component.translatable("mce.folks.none"), b.x(), b.top(), Game.muted());
            return;
        }
        selected = Math.min(selected, all.size() - 1);
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() - fits(b)));
        for (int i = scroll; i < all.size() && i < scroll + fits(b); i++) {
            Folk f = all.get(i);
            int y = b.top() + (i - scroll) * ROW;
            boolean over = b.onLeft(mx, my) && my >= y - 3 && my < y + ROW - 3;
            if (i == selected || over)
                g.fill(b.x() - 4, y - 3, b.x() + b.wide(), y + ROW - 4, Ui.fade(Game.picked(), i == selected ? 1 : 0.5f));
            Pennant.draw(g, b.x(), y, f.color(), f.item(), 1);
            int left = b.x() + Pennant.WIDE + 8, right = b.x() + b.wide() - 5;
            Game.words(g, font, Ui.fit(font, f.name(), right - left), left, y + 1, Game.text());
            f.bar(g, left, right, y + 12, f.much(), 1);
            Game.words(g, font, Ui.fit(font, f.step(), right - left), left, y + 22, Game.muted());
        }
        detail(g, all.get(selected), b);
    }

    private void detail(GuiGraphics g, Folk f, Book b) {
        int x = b.right(), y = b.top(), w = b.wide();
        for (var row : Ui.rows(font, f.name(), w)) {
            Game.words(g, font, row, x, y, Game.gold());
            y += 10;
        }
        Game.diamond(g, x + 2, y + 2, 2, Game.gold(), 1);
        Game.rule(g, x + 7, x + w, y + 2, Game.line(), 1);
        y += 11;
        if (!f.about().isEmpty())
            for (var row : Ui.rows(font, f.about(), w)) {
                Game.words(g, font, row, x, y, Game.soft());
                y += 10;
            }
        y += 5;
        if (f.members().isEmpty()) return;
        Game.words(g, font, Component.translatable("mce.folks.members"), x, y, Game.muted());
        y += 14;
        for (var m : f.members()) {
            if (y > b.bottom() - 16) return;
            var face = m.face().get();
            if (face == null) Sign.NPC.draw(g, x + 3, y + 3, 1);
            else {
                g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF0A0D14);
                Faces.draw(g, face, x, y, 16, 1);
            }
            Game.words(g, font, Ui.fit(font, m.name(), w - 24), x + 23, y + 4, Game.text());
            y += 21;
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        Book b = Book.of(this);
        int row = (int) Math.floor((my - b.top() + 3) / ROW) + scroll;
        if (!b.onLeft(mx, my) || row < 0 || row >= kit.folks().size()) return false;
        selected = row;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        super.renderBackground(g, mx, my, partial);
        Book.draw(g, this);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        return quests.closes(this, key, scan) || super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
