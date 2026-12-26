package dev.mce.client.quest;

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

/** The third part of the journal (D54): chapters that were reached and endings that were found. */
final class ProgressScreen extends Screen implements Aside {
    private static final int ROW = 14;

    private final ClientQuests quests;
    private final StoryKit kit;
    private int scroll, height0;

    ProgressScreen(ClientQuests quests, StoryKit kit) {
        super(Component.translatable("mce.quest.journal"));
        this.quests = quests;
        this.kit = kit;
    }

    @Override
    protected void init() {
        Book.tabs(this, quests, kit, 2).forEach(this::addRenderableWidget);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        Book b = Book.of(this);
        if (kit.stories().isEmpty()) {
            Game.words(g, font, Component.translatable("mce.progress.none"), b.x(), b.top(), Game.muted());
            return;
        }
        scroll = Math.clamp(scroll, 0, Math.max(0, height0 - (b.bottom() - b.top())));
        // chapters on the left page, endings on the right one
        g.enableScissor(b.x() - 6, b.top() - 2, b.right() + b.wide() + 6, b.bottom());
        int y = b.top() - scroll;
        for (KitPayloads.Story s : kit.stories()) {
            Game.words(g, font, Ui.fit(font, quests.text(s.title()), b.wide()), b.x(), y, Game.gold());
            Game.rule(g, b.x(), b.x() + b.wide(), y + 11, Game.line(), 1);
            int a = part(g, "mce.progress.chapters", s.chapters(), Sign.SCENE, b.x(), y + 18, b.wide());
            int e = part(g, "mce.progress.endings", s.endings(), Sign.STAR, b.right(), y + 18, b.wide());
            y = Math.max(a, e) + 10;
        }
        height0 = y + scroll - b.top();
        g.disableScissor();
    }

    private int part(GuiGraphics g, String name, List<KitPayloads.Mark> all, Sign sign, int left, int y, int wide) {
        if (all.isEmpty()) return y;
        long seen = all.stream().filter(m -> !m.title().isEmpty()).count();
        Game.words(g, font, Component.translatable(name, seen, all.size()), left, y, Game.soft());
        y += ROW;
        for (KitPayloads.Mark m : all) {
            boolean known = !m.title().isEmpty();
            sign.draw(g, left, y - 1, 1, !known);
            for (var row : Ui.rows(font, known ? quests.text(m.title()) : "???", wide - 14)) {
                Game.words(g, font, row, left + 14, y, known ? Game.text() : Game.off());
                y += 10;
            }
            if (m.text().isPresent())
                for (var row : Ui.rows(font, quests.text(m.text().get()), wide - 14)) {
                    Game.words(g, font, row, left + 14, y, Game.muted());
                    y += 10;
                }
            y += 4;
        }
        return y;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        super.renderBackground(g, mx, my, partial);
        Book.draw(g, this);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll -= (int) Math.signum(dy) * ROW * 2;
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
