package dev.mce.client.quest;

import dev.mce.client.story.Sheet;
import dev.mce.client.story.StoryKit;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.KitPayloads;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The notes of the journal (D42): the list on the left, the picked one on the right; a click on it opens it. */
final class NotesScreen extends Screen implements Aside {
    private static final int ROW = 13;

    private final ClientQuests quests;
    private final StoryKit kit;
    private int selected, scroll;
    private Sheet sheet;

    NotesScreen(ClientQuests quests, StoryKit kit) {
        super(Component.translatable("mce.quest.journal"));
        this.quests = quests;
        this.kit = kit;
    }

    @Override
    protected void init() {
        Book.tabs(this, quests, kit, 1).forEach(this::addRenderableWidget);
        pick(selected);
    }

    private void pick(int i) {
        selected = i;
        List<KitPayloads.Note> all = kit.notes();
        sheet = i < all.size() ? kit.sheet(all.get(i)) : null;
        if (sheet != null)
            sheet.fit(
                    font,
                    Book.of(this).wide(),
                    Book.of(this).bottom() - Book.of(this).top());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        Book b = Book.of(this);
        int left = b.x(), top = b.top(), bottom = b.bottom();
        List<KitPayloads.Note> all = kit.notes();
        if (all.isEmpty()) {
            Game.words(g, font, Component.translatable("mce.note.none"), left, top, Game.muted());
            return;
        }
        int y = top;
        for (int i = scroll; i < all.size() && y < bottom - ROW; i++, y += ROW) {
            boolean hover = b.onLeft(mx, my) && my >= y && my < y + ROW;
            if (i == selected || hover)
                g.fill(left - 3, y - 3, left + b.wide(), y + ROW - 3, Ui.fade(Game.picked(), i == selected ? 1 : 0.5f));
            Sign.NOTE.draw(g, left, y - 1, 1);
            String name = Ui.fit(font, quests.text(all.get(i).title()), b.wide() - 16);
            Game.words(g, font, name, left + 14, y, i == selected ? Game.text() : Game.soft());
        }
        if (sheet != null)
            sheet.render(g, font, b.right(), top, b.wide(), Math.min(bottom - top, sheet.height()), 0, 1);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        super.renderBackground(g, mx, my, partial);
        Book.draw(g, this);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        List<KitPayloads.Note> all = kit.notes();
        Book b = Book.of(this);
        if (b.onLeft(mx, my)) {
            int i = (int) ((my - b.top()) / ROW) + scroll;
            if (i < all.size()) pick(i);
        } else if (b.onRight(mx, my) && selected < all.size()) minecraft.setScreen(kit.open(this, all.get(selected)));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, kit.notes().size() - 1), scroll - (int) Math.signum(dy)));
        return true;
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
