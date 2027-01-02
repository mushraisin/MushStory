package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.editor.Block.Group;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * What a document is made of from the left to the right, like the scale of a scene (D232): cards in groups, moved with the
 * mouse, with empty places that say what can be put there.
 */
final class Lane {
    static final int HEIGHT = 86;
    private static final int WIDE = 122, EMPTY = 74, GAP = 5, HEAD = 15, NEXT = 17;

    private record Put(Block block, Group group, int x, int w) {}

    private record Name(Group group, int x, int w, boolean first) {}

    private final Font font;
    private final TalkCast cast;
    private final DocTree tree;
    private List<Put> puts = List.of();
    private List<Name> names = List.of();
    /** Of one card. */
    int card = WIDE;

    private int left, top, right, wide, scroll;
    /** What is chosen, by what it is about: cards are made anew all the time. */
    Block picked;

    private Block held;
    private double fromX;
    private boolean moved;

    Lane(Font font, TalkCast cast, DocTree tree) {
        this.font = font;
        this.cast = cast;
        this.tree = tree;
    }

    void layout(List<Group> groups, int left, int top, int right) {
        this.left = left;
        this.top = top;
        this.right = right;
        List<Put> out = new ArrayList<>();
        List<Name> heads = new ArrayList<>();
        int x = 6;
        for (Group g : groups) {
            int from = x;
            for (Block b : g.blocks()) {
                int w = b.empty() ? Math.max(EMPTY, Math.min(110, font.width(b.head()) + 14)) : card;
                out.add(new Put(b, g, x, w));
                x += w + GAP;
            }
            x = Math.max(x, from + font.width(g.title()) + 14); // the name is read whole
            heads.add(new Name(g, from, x - GAP - from, heads.isEmpty()));
            x += NEXT;
        }
        puts = out;
        names = heads;
        wide = x - NEXT + 6;
        scroll = Math.clamp(scroll, 0, Math.max(0, wide - (right - left)));
        if (picked != null && block(picked) == null) picked = null;
    }

    /** The same thing as it is now. */
    Block block(Block of) {
        for (Put p : puts) if (p.block.same(of)) return p.block;
        return null;
    }

    Block find(String path) {
        for (Put p : puts) if (!p.block.empty() && !path.isEmpty() && p.block.path().equals(path)) return p.block;
        return null;
    }

    Block first() {
        for (Put p : puts) if (!p.block.empty()) return p.block;
        return null;
    }

    void reveal() {
        for (Put p : puts)
            if (p.block.same(picked)) {
                int room = right - left;
                scroll = Math.clamp(scroll, Math.max(0, p.x + p.w + 30 - room), Math.max(0, p.x - 30));
            }
    }

    /** The next card to one side. */
    void step(int by) {
        List<Block> all = puts.stream().map(Put::block).filter(b -> !b.empty()).toList();
        if (all.isEmpty()) return;
        int i = 0;
        for (int n = 0; n < all.size(); n++) if (all.get(n).same(picked)) i = n + by;
        picked = all.get(Math.clamp(i, 0, all.size() - 1));
        reveal();
    }

    // --- the mouse ---

    boolean over(double mx, double my) {
        return mx >= left && mx < right && my >= top && my < top + HEIGHT;
    }

    private Put at(double mx, double my) {
        if (!over(mx, my) || my < top + HEAD || my >= top + HEIGHT - 5) return null;
        double x = mx - left + scroll;
        for (Put p : puts) if (x >= p.x && x < p.x + p.w) return p;
        return null;
    }

    /** The card under the mouse, taken to be moved; null beside them. */
    Block press(double mx, double my) {
        Put p = at(mx, my);
        if (p == null) return null;
        held = !p.group.list().isEmpty() && p.block.list().equals(p.group.list()) ? p.block : null;
        fromX = mx;
        moved = false;
        return p.block;
    }

    /** A card is pulled along its list: the others make room. True when the document was changed. */
    boolean drag(double mx, double my) {
        if (held == null || !moved && Math.abs(mx - fromX) < 4) return false;
        Put p = at(mx, top + HEAD + 2);
        if (p == null || p.block.empty() || !p.block.list().equals(held.list()) || p.block.same(held)) return false;
        int from = held.index(), to = p.block.index();
        // only when the mouse is past the middle, or they would jump there and back
        double x = mx - left + scroll;
        if (to > from ? x < p.x + p.w / 2.0 : x > p.x + p.w / 2.0) return false;
        if (!moved) tree.history.remember(tree);
        moved = true;
        var all = Form.row(tree, held.list()).value().getAsJsonArray();
        all.asList().add(to, all.remove(from));
        held = Block.of(held.icon(), held.color(), held.head(), held.words(), held.list() + "[" + to + "]");
        picked = held;
        return true;
    }

    boolean release() {
        boolean was = held != null;
        held = null;
        return was && moved;
    }

    boolean scroll(double mx, double my, double by) {
        if (!over(mx, my)) return false;
        scroll = Math.clamp(scroll - (int) (Math.signum(by) * 46), 0, Math.max(0, wide - (right - left)));
        return true;
    }

    // --- the picture ---

    void render(GuiGraphics g, double mx, double my) {
        g.fillGradient(left, top, right, top + HEIGHT, 0xFF151927, 0xFF0E111B);
        g.fill(left, top, right, top + 1, 0xFF2A3148);
        Put hot = at(mx, my);
        g.enableScissor(left, top + 1, right, top + HEIGHT);
        g.pose().pushPose();
        g.pose().translate(left - scroll, 0, 0);
        for (Name n : names) {
            g.drawString(font, Ui.fit(font, n.group.title(), n.w), n.x + 1, top + 5, Ui.gold(), false);
            int words = Math.min(n.w, font.width(n.group.title()));
            g.fill(n.x + words + 5, top + 9, n.x + n.w, top + 10, Ui.fade(Ui.gold(), 0.25f));
            if (!n.first) Icon.PLAY.draw(g, n.x - 11, top + HEAD + 26, Ui.fade(Ui.gold(), 0.8f));
        }
        for (Put p : puts) {
            if (p.x + p.w < scroll || p.x > scroll + right - left) continue;
            if (p.block.empty()) empty(g, p, p == hot);
            else card(g, p, p == hot, p.block.same(picked));
        }
        g.pose().popPose();
        g.disableScissor();
        int room = right - left;
        if (wide > room) {
            int w = Math.max(20, room * room / wide), x = left + (room - w) * scroll / (wide - room);
            g.fill(x, top + HEIGHT - 3, x + w, top + HEIGHT - 1, Ui.fade(Ui.soft(), 0.6f));
        }
    }

    private String error(Block b) {
        for (var e : tree.errors.entrySet()) {
            String at = e.getKey();
            if (!b.path().isEmpty() && at.startsWith(b.path())) return e.getValue();
            if (b.path().isEmpty())
                for (String k : b.only().split(" ")) if (!k.isEmpty() && at.matches(k + "([.\\[].*)?")) return e.getValue();
        }
        return null;
    }

    private void card(GuiGraphics g, Put p, boolean hot, boolean on) {
        Block b = p.block;
        int x = p.x, y = top + HEAD + 2, x1 = x + p.w, y1 = top + HEIGHT - 6, color = 0xFF000000 | b.color();
        boolean bad = error(b) != null;
        plate(g, x, y, x1, y1, color, on, hot, bad);
        b.icon().draw(g, x + 6, y + 3, 0xFFFFFFFF);
        g.drawString(font, Ui.fit(font, b.head(), p.w - 24 - (bad ? 12 : 0)), x + 18, y + 4, 0xFFFFFFFF, false);
        if (bad) Icon.WARNING.draw(g, x1 - 12, y + 3, Ui.red());
        int text = x + 7;
        if (!b.who().isEmpty()) {
            cast.head(g, b.who(), x + 7, y + 19, 24);
            text += 29;
        } else if (!b.thing().isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(x + 5, y + 18, 0);
            g.pose().scale(1.6f, 1.6f, 1);
            g.renderItem(b.thing(), 0, 0);
            g.pose().popPose();
            text += 27;
        }
        int line = y + 18, room = x1 - text - 5;
        var all = Ui.rows(font, b.words(), room);
        for (int i = 0; i < Math.min(4, all.size()); i++, line += 10)
            g.drawString(font, all.get(i), text, line, on ? 0xFFFFFFFF : Ui.text(), false);
    }

    static void plate(GuiGraphics g, int x, int y, int x1, int y1, int color, boolean on, boolean hot, boolean bad) {
        g.fillGradient(x, y, x1, y1, on ? 0xFF38405C : hot ? 0xFF2C3350 : 0xFF232A40, on ? 0xFF262C42 : 0xFF181D2C);
        g.fillGradient(x, y, x1, y + 14, Ui.fade(color, on ? 0.55f : 0.36f), Ui.fade(color, on ? 0.38f : 0.22f));
        g.fill(x, y, x + 2, y1, 0xFF000000 | color);
        Ui.frame(g, x, y, x1, y1, bad ? Ui.red() : on ? Ui.gold() : hot ? Ui.soft() : 0xFF323A55);
    }

    /** A place where something can be put. */
    private void empty(GuiGraphics g, Put p, boolean hot) {
        place(g, font, p.block.icon(), p.block.head(), p.x, top + HEAD + 2, p.x + p.w, top + HEIGHT - 6, hot);
    }

    static void place(GuiGraphics g, Font font, Icon icon, String words, int x, int y, int x1, int y1, boolean hot) {
        int ink = hot ? Ui.green() : 0xFF4A5472, w = x1 - x;
        g.fill(x, y, x1, y1, hot ? 0x3040A060 : 0x18FFFFFF);
        for (int i = x; i < x1; i += 6) {
            g.fill(i, y, Math.min(x1, i + 3), y + 1, ink);
            g.fill(i, y1 - 1, Math.min(x1, i + 3), y1, ink);
        }
        for (int i = y; i < y1; i += 6) {
            g.fill(x, i, x + 1, Math.min(y1, i + 3), ink);
            g.fill(x1 - 1, i, x1, Math.min(y1, i + 3), ink);
        }
        icon.draw(g, x + w / 2f, y + 20, 11, 0, hot ? Ui.green() : Ui.soft(), false);
        var all = Ui.rows(font, words, w - 6);
        for (int i = 0; i < Math.min(2, all.size()); i++)
            g.drawString(font, all.get(i), x + (w - font.width(all.get(i))) / 2, y + 32 + i * 10, hot ? Ui.text() : Ui.soft(), false);
    }

    /** What is wrong with the card under the mouse, or null. */
    String trouble(double mx, double my) {
        Put p = at(mx, my);
        return p == null || p.block.empty() ? null : error(p.block);
    }
}
