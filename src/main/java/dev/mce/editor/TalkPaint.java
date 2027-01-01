package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.editor.TalkFlow.Bit;
import dev.mce.editor.TalkFlow.Laid;
import dev.mce.editor.TalkPage.Kind;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** Draws the page of a talk (D150). All places are those of {@link TalkFlow}. */
final class TalkPaint {
    private static final int LINE = TalkFlow.LINE, PAD = TalkFlow.PAD, MARGIN = 9;

    private final Font font;
    private final TalkFlow flow;
    private final TalkCast cast;
    private final DialogueGraph graph;

    TalkPaint(Font font, TalkFlow flow, TalkCast cast, DialogueGraph graph) {
        this.font = font;
        this.flow = flow;
        this.cast = cast;
        this.graph = graph;
    }

    /** Of whatever depends on something. */
    private static final int VIOLET = 0xFFC9A3F0;

    /** What is picked and what the mouse does. */
    record State(TalkPage.Row picked, int act, TalkInk ink, double mx, double my, TalkPage.Row gap, int draggedTo, int width) {}

    void page(GuiGraphics g, State s) {
        for (Laid l : flow.rows) {
            boolean on = TalkFlow.same(l.row(), s.picked), hot = s.my >= l.y() && s.my < l.y() + l.h() && s.mx >= 0 && s.mx < s.width;
            for (int d = 1; d <= l.row().depth(); d++) {
                int x = d * TalkFlow.STEP - 7;
                g.fill(x, l.y(), x + 1, l.y() + l.h(), Ui.fade(Ui.gold(), 0.3f));
            }
            if (on) g.fill(l.x(), l.y(), s.width - 2, l.y() + l.h(), Ui.fade(Ui.gold(), 0.1f));
            else if (hot) g.fill(l.x(), l.y(), s.width - 2, l.y() + l.h(), 0x0CFFFFFF);
            String error = l.row().kind() == Kind.PART ? flow.say.nodes.error(l.row().node()) : null;
            if (error != null || on) g.fill(l.x(), l.y(), l.x() + 1, l.y() + l.h(), error != null ? Ui.red() : Ui.gold());
            row(g, l, s, on);
        }
        if (s.gap != null) gap(g, s);
    }

    private void gap(GuiGraphics g, State s) {
        boolean top = s.gap == TalkPage.TOP;
        Laid l = top ? flow.rows.get(0) : flow.of(s.gap);
        if (l == null) return;
        int y = top ? l.y() + 1 : l.y() + l.h();
        g.fill(l.x() + 4, y - 1, s.width - 4, y, Ui.fade(Ui.green(), 0.8f));
        g.fill(l.x() - 2, y - 6, l.x() + 9, y + 5, Ui.deep(0xFF));
        Icon.PLUS.draw(g, l.x() - 1, y - 5, Ui.green());
    }

    private void row(GuiGraphics g, Laid l, State s, boolean on) {
        JsonObject n = l.node();
        int y = l.y() + PAD;
        if (l.line()) speaker(g, l, y);
        else if (l.row().kind() == Kind.WAY) way(g, l, y);
        else if (l.row().kind() == Kind.PART)
            NodeWords.icon(n).draw(g, l.x() + 5, y - 1, NodeWords.color(n));
        else if (l.other()) when(g, l, y, s.width);
        else if (l.row().kind() == Kind.REMINDER) Icon.TALK.draw(g, l.x() + 16, y - 1, Ui.off());
        else Icon.of(l.row().kind() == Kind.GOTO ? "lead" : "warning", Icon.GOAL).draw(g, l.x() + 5, y - 1, Ui.off());

        TalkInk ink = on ? s.ink : null;
        if (ink != null) marked(g, l, ink);
        String who = l.other() ? flow.speaker(l.row()) : DialogueGraph.text(n, "speaker");
        int color = switch (l.row().kind()) {
            case PART -> l.line() || l.key() != null ? Ui.text() : Ui.soft();
            case WAY -> l.key() == null ? Ui.soft() : Ui.text();
            case REMINDER, OTHER -> Ui.soft();
            default -> Ui.off();
        };
        for (Bit b : l.bits()) {
            if (b.act() < 0) g.drawString(font, b.text(), b.x(), b.y(), color, false);
            else {
                JsonObject cue = DialogueGraph.list(n, "acts").get(b.act()).getAsJsonObject();
                boolean picked = on && s.act == b.act(), lit = TalkFlow.act(l, s.mx, s.my) == b;
                if (l.mime()) deed(g, b, cue, picked, lit);
                else chip(g, b, cue, who, picked, lit);
            }
        }
        if (l.key() != null && empty(l) && ink == null)
            g.drawString(font, I18n.get("mce.editor.talk.empty"), l.words() + chips(l), l.bits().get(0).y(), Ui.off(), false);
        if (ink != null) caret(g, flow.caret(l, ink.caret), 1);
        if (on && s.draggedTo >= 0) caret(g, flow.caret(l, s.draggedTo), 2);
    }

    /** Other words of the line above: when they are said instead of it. */
    private void when(GuiGraphics g, Laid l, int y, int width) {
        int left = l.x() + TalkFlow.NAME;
        g.fill(l.x() + 9, l.y() - 3, l.x() + 10, y + 4, Ui.fade(VIOLET, 0.5f));
        g.fill(l.x() + 9, y + 3, left - 14, y + 4, Ui.fade(VIOLET, 0.5f));
        Icon.BRANCH.draw(g, left - 12, y - 1, VIOLET);
        g.drawString(font, Ui.fit(font, flow.say.nodes.condition(l.node()), width - left - 6), left, y, VIOLET, false);
    }

    private static boolean empty(Laid l) {
        return l.bits().stream().noneMatch(b -> b.act() < 0 && !b.text().isEmpty());
    }

    private static int chips(Laid l) {
        return l.bits().stream().filter(b -> b.act() >= 0).mapToInt(b -> b.w() + 3).sum();
    }

    private void marked(GuiGraphics g, Laid l, TalkInk ink) {
        if (ink.from() == ink.to()) return;
        for (Bit b : l.bits()) {
            if (b.act() >= 0) continue;
            int from = Math.max(ink.from(), b.from()) - b.from(), to = Math.min(ink.to(), b.to()) - b.from();
            if (from >= to) continue;
            int x = b.x() + font.width(b.text().substring(0, from));
            g.fill(x, b.y() - 2, b.x() + font.width(b.text().substring(0, to)), b.y() + LINE - 3, Ui.fade(Ui.blue(), 0.45f));
        }
    }

    private void caret(GuiGraphics g, int[] at, int wide) {
        if (wide == 1 && Util.getMillis() / 400 % 2 == 1) return;
        g.fill(at[0] - 1, at[1] - 2, at[0] - 1 + wide, at[1] + LINE - 3, wide == 1 ? Ui.text() : Ui.gold());
    }

    /** Whose line it is, and to whom it is said. */
    private void speaker(GuiGraphics g, Laid l, int y) {
        String who = DialogueGraph.text(l.node(), "speaker"), to = DialogueGraph.text(l.node(), "to");
        int color = cast.color(who), x = l.x() + 4;
        cast.head(g, who, x, y - 2, 11);
        int room = TalkFlow.NAME - 20 - (to.isEmpty() ? 0 : 17);
        String name = flow.say.person(who);
        g.drawString(font, Ui.fit(font, name, room), x + 15, y, color, false);
        if (to.isEmpty()) return;
        int right = l.x() + TalkFlow.NAME - 11;
        Icon.CLOSED.draw(g, right - 9, y - 1, Ui.off());
        cast.head(g, to, right, y - 1, 8);
    }

    private void way(GuiGraphics g, Laid l, int y) {
        var kind = l.row().way().kind();
        if (kind != DialogueGraph.Port.Kind.OPTION) {
            Icon icon = kind == DialogueGraph.Port.Kind.TIMEOUT ? Icon.WAIT : Icon.BRANCH;
            icon.draw(g, l.x() + 5, y - 1, VIOLET);
            return;
        }
        var all = DialogueGraph.list(l.node(), "options");
        for (int i = 0; i < all.size(); i++)
            if (all.get(i) == l.row().way().holder()) {
                String number = String.valueOf(i + 1);
                g.fill(l.x() + 4, y - 2, l.x() + 15, y + 9, Ui.fade(Ui.gold(), 0.22f));
                g.drawString(font, number, l.x() + 10 - font.width(number) / 2, y, Ui.gold(), false);
            }
    }

    /** Something that happens at a word: a small sign between the words. */
    private void chip(GuiGraphics g, Bit b, JsonObject cue, String speaker, boolean picked, boolean lit) {
        boolean pause = CuePieces.pause(cue);
        String who = DialogueGraph.text(cue, "who");
        int color = pause ? Ui.gold() : TalkWords.body(cue) ? cast.color(who.isEmpty() ? speaker : who) : 0xFF7FD3D0;
        cap(g, b, color, picked, lit);
        int x = b.x() + 2;
        if (TalkFlow.other(cue, speaker)) {
            cast.head(g, who, x + 1, b.y() - 1, 8);
            x += 10;
        }
        TalkWords.icon(cue).draw(g, x, b.y() - 1, color);
        if (pause) g.drawString(font, TalkWords.seconds(cue), x + 11, b.y(), color, false);
    }

    private static void cap(GuiGraphics g, Bit b, int color, boolean picked, boolean lit) {
        int x0 = b.x(), y0 = b.y() - 2, x1 = b.x() + b.w(), y1 = b.y() + LINE - 3;
        float a = picked ? 0.4f : lit ? 0.28f : 0.16f;
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, Ui.fade(color, a));
        g.fill(x0, y0 + 1, x1, y1 - 1, Ui.fade(color, a));
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, Ui.fade(color, a));
        if (picked) Ui.frame(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, Ui.gold());
    }

    /** Something done between the lines, in words. */
    private void deed(GuiGraphics g, Bit b, JsonObject cue, boolean picked, boolean lit) {
        String who = DialogueGraph.text(cue, "who");
        boolean body = TalkWords.body(cue) && !CuePieces.until(cue); // whom it waits for is in its words
        int color = body ? cast.color(who) : CuePieces.pause(cue) ? Ui.gold() : 0xFF7FD3D0, x = b.x() + 2;
        cap(g, b, color, picked, lit);
        TalkWords.icon(cue).draw(g, x, b.y() - 1, color);
        x += 12;
        if (body) {
            cast.head(g, who, x, b.y() - 1, 8);
            String name = flow.say.person(who);
            g.drawString(font, name, x + 10, b.y(), color, false);
            x += 14 + font.width(name);
        }
        g.drawString(font, b.text(), x, b.y(), Ui.soft(), false);
    }

    /** The place between two rows under the mouse, where something can be put in. */
    TalkPage.Row between(double mx, double my) {
        if (my < 5 && my > -4 && mx >= -4 && mx < MARGIN + 4) return TalkPage.TOP;
        for (Laid l : flow.rows) {
            boolean near = Math.abs(my - l.y() - l.h()) <= 3 && mx >= l.x() - 4 && mx < l.x() + MARGIN + 4;
            if (near && l.row().open()) return l.row();
        }
        return null;
    }
}
