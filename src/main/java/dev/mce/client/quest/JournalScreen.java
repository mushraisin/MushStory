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
    private static final String[] PARTS = {"", "mce.quest.thoughts", "mce.quest.done"};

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
        for (int part = 0; part < PARTS.length; part++)
            for (QuestPayloads.Quest q : quests.quests()) if (part(q) == part) out.add(q);
        return out;
    }

    /** Tasks, then what the hero thinks about, then all that is over. */
    private static int part(QuestPayloads.Quest q) {
        return q.status() != 1 ? 2 : q.thoughts() ? 1 : 0;
    }

    /** One line of the left page: a quest, or the name of a part with -1. */
    private record Line(int quest, int y, String head) {}

    private List<Line> lines(List<QuestPayloads.Quest> list, Book b) {
        List<Line> out = new ArrayList<>();
        int y = b.top(), now = 0;
        for (int i = scroll; i < list.size() && y < b.bottom() - ROW; i++) {
            if (part(list.get(i)) != now) {
                now = part(list.get(i));
                y += i == scroll ? 0 : 4;
                out.add(new Line(-1, y, PARTS[now]));
                y += ROW;
            }
            out.add(new Line(i, y, ""));
            y += ROW;
        }
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        Font font = this.font;
        List<QuestPayloads.Quest> list = ordered();
        Book b = Book.of(this);
        int left = b.x(), top = b.top();
        if (list.isEmpty()) {
            Game.words(g, font, Component.translatable("mce.quest.none"), left, top, Game.muted());
            return;
        }
        selected = Math.min(selected, list.size() - 1);
        for (Line l : lines(list, b)) {
            int i = l.quest(), y = l.y();
            if (i < 0) {
                Game.words(g, font, Component.translatable(l.head()), left, y, Game.muted());
                continue;
            }
            QuestPayloads.Quest q = list.get(i);
            boolean hover = mouseX >= left && mouseX < left + b.wide() && mouseY >= y && mouseY < y + ROW;
            if (i == selected || hover)
                g.fill(left - 3, y - 3, left + b.wide(), y + ROW - 3, Ui.fade(Game.picked(), i == selected ? 1 : 0.5f));
            int color = q.status() == 1 ? Game.text() : q.status() == 2 ? Game.green() : Game.red();
            (q.thoughts() ? Sign.NOTE : q.status() == 1 ? Sign.QUEST : q.status() == 2 ? Sign.STAR : Sign.CROSS).draw(g, left, y - 1, 1);
            Game.words(g, font, Ui.fit(font, quests.text(q.titleKey()), b.wide() - 16), left + 14, y, color);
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
        if (q.status() != 1 && !q.thoughts()) {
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
            if (o.kind().equals("think")) {
                y = thought(g, font, o, x, y, w);
                continue;
            }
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

    /** The hero writes to themselves: slanted, and under it what came of it. */
    private int thought(GuiGraphics g, Font font, QuestPayloads.Objective o, int x, int y, int w) {
        int from = y;
        var slanted = net.minecraft.network.chat.Style.EMPTY.withItalic(true);
        for (FormattedCharSequence line : font.split(Component.literal(quests.text(o.textKey())).withStyle(slanted), w - 10)) {
            Game.words(g, font, line, x + 8, y, o.done() ? Game.muted() : Game.text());
            y += 10;
        }
        g.fill(x, from - 1, x + 1, y - 2, o.done() ? Game.line() : Game.gold());
        if (o.answer().isPresent()) {
            y += 2;
            for (FormattedCharSequence line : font.split(Component.literal(quests.text(o.answer().get())).withStyle(slanted), w - 22)) {
                Game.words(g, font, line, x + 20, y, Game.soft());
                y += 10;
            }
        }
        return y + 5;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        List<QuestPayloads.Quest> list = ordered();
        Book b = Book.of(this);
        for (Line l : lines(list, b)) {
            if (l.quest() < 0 || !b.onLeft(mouseX, mouseY) || mouseY < l.y() || mouseY >= l.y() + ROW) continue;
            selected = l.quest();
            if (list.get(selected).status() == 1) quests.track(list.get(selected).id());
            return true;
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
