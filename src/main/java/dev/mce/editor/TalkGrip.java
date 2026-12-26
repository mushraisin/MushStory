package dev.mce.editor;

import dev.mce.editor.TalkFlow.Laid;

/** The mouse on the page of a talk (D150): picks, marks letters, takes a remark to another word and a row to another place. */
final class TalkGrip {
    private enum Hold {
        NOTHING,
        LETTERS,
        REMARK,
        ROW,
        FIGURE
    }

    private final DocTree tree;
    private final TalkHand hand;
    private final TalkFlow flow;
    private final TalkWrite write;
    private final TalkPaint paint;
    private final TalkFigure figure;

    private Hold hold = Hold.NOTHING;
    private boolean moved;
    /** The letter a remark is held over, -1 for none. */
    private int letter = -1;
    /** The row that is held would stand below this one. */
    private TalkPage.Row below;

    TalkGrip(DocTree tree, TalkHand hand, TalkFlow flow, TalkWrite write, TalkPaint paint, TalkFigure figure) {
        this.tree = tree;
        this.hand = hand;
        this.flow = flow;
        this.write = write;
        this.paint = paint;
        this.figure = figure;
    }

    boolean free() {
        return hold == Hold.NOTHING;
    }

    int word() {
        return moved ? letter : -1;
    }

    /** Between which rows something would be put in. */
    TalkPage.Row gap(boolean over, double x, double y) {
        if (hold == Hold.ROW && moved) return below;
        return over && free() ? paint.between(x, y) : null;
    }

    void turn() {
        hold = Hold.FIGURE;
    }

    /** A click at {@code x, y} of the page. */
    /** When a row was picked last: a second click opens what it is about. */
    private long clicked;

    void take(double x, double y, double mx, double my, boolean shift) {
        moved = false;
        TalkPage.Row gap = paint.between(x, y);
        if (gap != null) {
            hand.offer(gap);
            return;
        }
        Laid l = flow.at(y);
        if (l == null) {
            hand.pick(null, -1);
            return;
        }
        TalkFlow.Bit b = TalkFlow.act(l, x, y);
        if (b != null) {
            hand.pick(l.row(), b.act());
            hold = l.said() ? Hold.REMARK : Hold.ROW;
        } else if (l.key() != null && x >= l.words() - 3) {
            int at = flow.letter(l, x, y);
            if (shift && hand.ink != null && TalkFlow.same(l.row(), hand.picked)) hand.ink.put(at, true);
            else hand.write(l.row(), at);
            hold = Hold.LETTERS;
        } else if (l.row().kind() == TalkPage.Kind.GOTO) hand.come(l.row().node());
        else {
            long now = net.minecraft.Util.getMillis();
            boolean twice = now - clicked < 350 && TalkFlow.same(l.row(), hand.picked);
            clicked = now;
            hand.pick(l.row(), -1);
            if (twice) hand.open();
            else hold = Hold.ROW;
        }
    }

    boolean drag(double x, double y, double dx, double dy) {
        if (free()) return false;
        moved |= Math.abs(dx) + Math.abs(dy) > 0.5;
        Laid l = hand.laid();
        if (hold == Hold.FIGURE) figure.doll.figure.turn(dx, dy);
        else if (hold == Hold.ROW) below = under(y);
        else if (l != null && l.key() != null) {
            int at = flow.letter(l, x, y);
            if (hold == Hold.REMARK) letter = at;
            else if (hand.ink != null) hand.ink.put(at, true);
        }
        return true;
    }

    /** Below which row something lands; what is not possible leaves it as it was. */
    private TalkPage.Row under(double y) {
        Laid l = flow.at(y);
        if (l == null) return below;
        int i = flow.rows.indexOf(l);
        if (y < l.y() + l.h() / 2.0) i--;
        if (i < 0) return TalkPage.TOP;
        return flow.rows.get(i).row().open() ? flow.rows.get(i).row() : below;
    }

    boolean drop() {
        Hold held = hold;
        hold = Hold.NOTHING;
        if (moved && held == Hold.REMARK && letter >= 0) {
            int word = TalkInk.word(write.words(hand.laid().key()), letter);
            int[] now = {hand.act};
            hand.change(() -> now[0] = TalkWrite.shift(hand.laid().node(), hand.act, word));
            hand.pick(hand.picked, now[0]);
        }
        if (moved && held == Hold.ROW && below != null && hand.picked.kind() == TalkPage.Kind.PART) {
            int node = hand.picked.node();
            tree.history.remember(tree);
            if (write.move(node, below)) hand.pick(hand.row(node), -1);
        }
        letter = -1;
        below = null;
        return held != Hold.NOTHING;
    }
}
