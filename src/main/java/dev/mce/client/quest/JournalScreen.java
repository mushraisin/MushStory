package dev.mce.client.quest;

import dev.mce.client.story.StoryKit;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.QuestPayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Quest journal (J): quests on the left, the selected one on the right; click to track. */
final class JournalScreen extends Screen implements Aside {
    private static final int ROW = 13;

    private final ClientQuests quests;
    private final StoryKit kit;
    private int selected;
    private int scroll;

    JournalScreen(ClientQuests quests, StoryKit kit) {
        super(Component.translatable("mce.quest.journal"));
        this.quests = quests;
        this.kit = kit;
        quests.tracked().ifPresent(t -> selected = Math.max(0, quests.quests().indexOf(t)));
    }

    @Override
    protected void init() {
        Book.tabs(this, quests, kit, 0).forEach(this::addRenderableWidget);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        Book.draw(g, this);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        return quests.closes(this, key, scan) || super.keyPressed(key, scan, mods);
    }

    private List<QuestPayloads.Quest> ordered() {
        List<QuestPayloads.Quest> out = new ArrayList<>();
        quests.quests().stream().filter(q -> q.status() == 1).forEach(out::add);
        quests.quests().stream().filter(q -> q.status() != 1).forEach(out::add);
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        Font font = this.font;
        List<QuestPayloads.Quest> list = ordered();
        Book b = Book.of(this);
        int left = b.x(), top = b.top(), bottom = b.bottom();
        if (list.isEmpty()) {
            Game.words(g, font, Component.translatable("mce.quest.none"), left, top, Game.muted());
            return;
        }
        selected = Math.min(selected, list.size() - 1);
        int y = top;
        boolean finishedHeader = false;
        for (int i = scroll; i < list.size() && y < bottom - ROW; i++) {
            QuestPayloads.Quest q = list.get(i);
            if (q.status() != 1 && !finishedHeader) {
                finishedHeader = true;
                y += 4;
                Game.words(g, font, Component.translatable("mce.quest.done"), left, y, Game.muted());
                y += ROW;
            }
            boolean hover = mouseX >= left && mouseX < left + b.wide() && mouseY >= y && mouseY < y + ROW;
            if (i == selected || hover)
                g.fill(left - 3, y - 3, left + b.wide(), y + ROW - 3, Ui.fade(Game.picked(), i == selected ? 1 : 0.5f));
            int color = q.status() == 1 ? Game.text() : q.status() == 2 ? Game.green() : Game.red();
            (q.status() == 1 ? Sign.QUEST : q.status() == 2 ? Sign.STAR : Sign.CROSS).draw(g, left, y - 1, 1);
            Game.words(g, font, Ui.fit(font, quests.text(q.titleKey()), b.wide() - 16), left + 14, y, color);
            y += ROW;
        }
        renderDetail(g, font, list.get(selected), b.right(), top, b.wide());
    }

    private void renderDetail(GuiGraphics g, Font font, QuestPayloads.Quest q, int x, int y, int w) {
        for (FormattedCharSequence line : Ui.rows(font, quests.text(q.titleKey()), w)) {
            Game.words(g, font, line, x, y, Game.gold());
            y += 10;
        }
        Game.diamond(g, x + 2, y + 2, 2, Game.gold(), 1);
        Game.rule(g, x + 7, x + w, y + 2, Game.line(), 1);
        y += 10;
        if (q.status() != 1) {
            Game.words(
                    g,
                    font,
                    Component.translatable(q.status() == 2 ? "mce.quest.status.completed" : "mce.quest.status.failed"),
                    x,
                    y,
                    Game.muted());
            y += 12;
        } else if (quests.tracked().filter(t -> t.id().equals(q.id())).isPresent()) {
            Game.words(g, font, Component.translatable("mce.quest.track"), x + 14, y, Game.blue());
            Sign.EYE.draw(g, x, y - 1, 1);
            y += 12;
        }
        if (q.descKey().isPresent()) {
            for (FormattedCharSequence line :
                    font.split(Component.literal(quests.text(q.descKey().get())), w)) {
                Game.words(g, font, line, x, y, Game.soft());
                y += 10;
            }
            y += 6;
        }
        for (QuestPayloads.Objective o : q.objectives()) {
            int color = o.done() ? Game.green() : o.optional() ? Game.muted() : Game.text();
            (o.done() ? Sign.CHECK : ClientQuests.sign(o)).draw(g, x, y - 1, 1);
            String count = o.need() > 1 ? " (" + o.have() + "/" + o.need() + ")" : "";
            String opt = o.optional()
                    ? " " + Component.translatable("mce.quest.optional").getString()
                    : "";
            for (FormattedCharSequence line :
                    font.split(Component.literal(quests.text(o.textKey()) + count + opt), w - 14)) {
                Game.words(g, font, line, x + 14, y, color);
                y += 10;
            }
            if (o.need() > 1) {
                Game.bar(g, x + 14, x + w, y, (float) o.have() / o.need(), color, 1f);
                y += 6;
            }
            y += 3;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        List<QuestPayloads.Quest> list = ordered();
        Book b = Book.of(this);
        int y = b.top();
        boolean finishedHeader = false;
        for (int i = scroll; i < list.size(); i++) {
            if (list.get(i).status() != 1 && !finishedHeader) {
                finishedHeader = true;
                y += 4 + ROW;
            }
            if (b.onLeft(mouseX, mouseY) && mouseY >= y && mouseY < y + ROW) {
                selected = i;
                if (list.get(i).status() == 1) quests.track(list.get(i).id());
                return true;
            }
            y += ROW;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, ordered().size() - 1), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
