package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.editor.TalkFlow.Laid;
import dev.mce.editor.TalkPage.Kind;
import dev.mce.editor.TalkPage.Row;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/**
 * A talk from the left to the right (D232): a card for every line and every part, in the order the player meets them. Of a
 * choice one answer is followed; a click on another answer shows what comes after that one.
 */
final class TalkLane {
    static final int HEIGHT = 90;
    private static final int WIDE = 150, SMALL = 96, GAP = 10, HEAD = 15, CHIP = 13, WAY = 11;
    private static final int VIOLET = 0xC9A3F0;

    /** Something in a card that is picked by itself: an answer, or what happens in a line. */
    private record Spot(Row row, int act, int x, int y, int w, int h) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** @param under what is put in before this card comes below that row; {@code l} null: the place for one more */
    private record Put(Laid l, Row under, int x, int w, List<Laid> ways, List<Spot> spots) {}

    private record Name(String title, int x, int w, int color) {}

    private final Font font;
    private final TalkFlow flow;
    private final TalkCast cast;
    private final TalkWrite write;
    private final TalkHand hand;
    /** Which answer of a part is followed. */
    private final Map<Integer, Integer> chosen = new HashMap<>();

    private List<Put> puts = List.of();
    private List<Name> names = List.of();
    private int left, top, right, wide, scroll;

    private Row held, drop;
    private double fromX;
    private boolean moved;
    private long clicked;

    TalkLane(Font font, TalkFlow flow, TalkCast cast, TalkWrite write, TalkHand hand) {
        this.font = font;
        this.flow = flow;
        this.cast = cast;
        this.write = write;
        this.hand = hand;
    }

    // --- where everything stands ---

    /** The answers around what is picked are the ones that are followed. */
    private void follow() {
        int i = hand.picked == null ? -1 : flow.rows.indexOf(flow.of(hand.picked));
        if (i < 0) return;
        int depth = hand.picked.kind() == Kind.WAY ? hand.picked.depth() + 1 : hand.picked.depth();
        for (; i >= 0 && depth > 0; i--) {
            Row r = flow.rows.get(i).row();
            if (r.kind() != Kind.WAY || r.depth() >= depth) continue;
            depth = r.depth();
            chosen.put(r.node(), number(i));
        }
    }

    /** Which of the ways of its part a row is. */
    private int number(int at) {
        int n = 0;
        Row r = flow.rows.get(at).row();
        for (int i = 0; i < at; i++) if (flow.rows.get(i).row().kind() == Kind.WAY && flow.rows.get(i).row().node() == r.node()) n++;
        return n;
    }

    private List<Laid> ways(int node) {
        return flow.rows.stream().filter(l -> l.row().kind() == Kind.WAY && l.row().node() == node).toList();
    }

    void layout(int left, int top, int right) {
        this.left = left;
        this.top = top;
        this.right = right;
        follow();
        List<Put> out = new ArrayList<>();
        List<Name> heads = new ArrayList<>();
        int x = 8, from = 8, hidden = Integer.MAX_VALUE, depth = 0, color = Plan.GOLD;
        String title = Plan.say("talk.itself");
        Row under = TalkPage.TOP;
        for (int i = 0; i < flow.rows.size(); i++) {
            Laid l = flow.rows.get(i);
            Row r = l.row();
            if (r.depth() > hidden) continue;
            hidden = Integer.MAX_VALUE;
            boolean way = r.kind() == Kind.WAY;
            if (way && number(i) != Math.min(chosen.getOrDefault(r.node(), 0), ways(r.node()).size() - 1)) {
                hidden = r.depth();
                continue;
            }
            boolean back = r.depth() < depth;
            if (back && under.open()) x = more(out, under, x);
            if (way || back || r.kind() == Kind.LOST) {
                if (x > from) heads.add(new Name(title, from, x - GAP - from, color));
                if (x > from) x += 8;
                from = x;
                title = way ? answer(l, number(i)) : back ? Plan.say("talk.on") : I18n.get("mce.editor.talk.lost");
                color = way ? Plan.VIOLET : back ? Plan.GOLD : Plan.RED;
            }
            depth = way ? r.depth() + 1 : r.depth();
            if (way || r.kind() == Kind.LOST) {
                under = r;
                continue;
            }
            Put p = card(l, under, x);
            out.add(p);
            x += p.w + GAP;
            under = r;
        }
        if (under.open()) x = more(out, under, x);
        if (x > from) heads.add(new Name(title, from, Math.max(x - GAP - from, 60), color));
        puts = out;
        names = heads;
        wide = x + 6;
        scroll = Math.clamp(scroll, 0, Math.max(0, wide - (right - left)));
    }

    private int more(List<Put> out, Row under, int x) {
        out.add(new Put(null, under, x, 74, List.of(), List.of()));
        return x + 74 + GAP;
    }

    private String answer(Laid l, int n) {
        String s = l.key() != null ? write.words(l.key()) : flow.say.nodes.way(l.row().way());
        return l.key() != null ? Plan.say("talk.answer", n + 1, s) : s;
    }

    private Put card(Laid l, Row under, int x) {
        List<Laid> ways = l.row().kind() == Kind.PART ? ways(l.row().node()) : List.of();
        int w = l.line() || !ways.isEmpty() ? WIDE : l.mime() ? 122 : SMALL + 14, y = top + HEAD + 2;
        List<Spot> spots = new ArrayList<>();
        int rows = Math.max(1, (HEIGHT - HEAD - 8 - 15 - (l.key() != null ? 10 : 0)) / WAY), columns = Math.ceilDiv(ways.size(), rows);
        if (columns > 1) w = columns * 112 + 8;
        int first = y + 16 + (l.key() != null ? 10 : 0), one = columns == 0 ? 0 : (w - 8) / columns;
        for (int i = 0; i < ways.size(); i++)
            spots.add(new Spot(ways.get(i).row(), -1, x + 5 + i / rows * one, first + i % rows * WAY, one - 2, WAY));
        int acts = l.acts() ? DialogueGraph.list(l.node(), "acts").size() : 0;
        for (int i = 0; i < Math.min(acts, (w - 10) / CHIP); i++)
            spots.add(new Spot(l.row(), i, x + 6 + i * CHIP, top + HEIGHT - 6 - CHIP, CHIP - 1, CHIP - 1));
        return new Put(l, under, x, w, ways, spots);
    }

    /** What is picked, or played now, comes into sight. */
    void see(Laid l) {
        for (Put p : puts) {
            if (p.l == null || !holds(p, l.row())) continue;
            int room = right - left;
            scroll = Math.clamp(scroll, Math.max(0, p.x + p.w + 60 - room), Math.max(0, p.x - 60));
        }
    }

    private static boolean holds(Put p, Row r) {
        return TalkFlow.same(p.l.row(), r) || p.ways.stream().anyMatch(w -> TalkFlow.same(w.row(), r));
    }

    /** The next card to one side. */
    void step(int by) {
        List<Laid> all = puts.stream().filter(p -> p.l != null).map(Put::l).toList();
        for (int i = 0; i < all.size(); i++)
            if (TalkFlow.same(all.get(i).row(), hand.picked)) {
                Laid to = all.get(Math.clamp(i + by, 0, all.size() - 1));
                hand.pick(to.row(), -1);
                see(to);
                return;
            }
        if (!all.isEmpty()) hand.pick(all.get(0).row(), -1);
    }

    // --- the mouse ---

    boolean over(double mx, double my) {
        return mx >= left && mx < right && my >= top && my < top + HEIGHT;
    }

    private double at(double mx) {
        return mx - left + scroll;
    }

    private Put card(double mx, double my) {
        if (!over(mx, my) || my < top + HEAD) return null;
        for (Put p : puts) if (at(mx) >= p.x && at(mx) < p.x + p.w) return p;
        return null;
    }

    /** Between which cards the mouse is, where something can be put in. */
    private Put gap(double mx, double my) {
        if (!over(mx, my) || my < top + HEAD) return null;
        for (Put p : puts) if (p.l != null && at(mx) >= p.x - GAP && at(mx) < p.x && p.under.open()) return p;
        return null;
    }

    boolean click(double mx, double my) {
        if (!over(mx, my)) return false;
        Put gap = gap(mx, my), p = card(mx, my);
        if (gap != null) hand.offer(gap.under);
        if (p == null) return true;
        if (p.l == null) {
            hand.pick(p.under.kind() == null ? null : p.under, -1);
            hand.add("line");
            return true;
        }
        for (Spot s : p.spots)
            if (s.has(at(mx), my)) {
                hand.pick(s.row, s.act);
                return true;
            }
        if (p.l.row().kind() == Kind.GOTO) {
            hand.come(p.l.row().node());
            return true;
        }
        long now = net.minecraft.Util.getMillis();
        boolean twice = now - clicked < 350 && TalkFlow.same(p.l.row(), hand.picked);
        clicked = now;
        hand.pick(p.l.row(), -1);
        if (twice && hand.opens() != null) hand.open();
        else if (twice) hand.write(p.l.row(), -1);
        else if (p.l.row().kind() == Kind.PART) held = p.l.row();
        fromX = mx;
        moved = false;
        return true;
    }

    boolean drag(double mx) {
        if (held == null) return false;
        moved |= Math.abs(mx - fromX) > 5;
        drop = null;
        double least = Double.MAX_VALUE;
        for (Put p : puts) {
            double far = Math.abs(at(mx) - p.x + GAP / 2.0);
            if (!p.under.open() || far >= least) continue;
            least = far;
            drop = p.under;
        }
        return true;
    }

    boolean release(DocTree tree) {
        if (held == null) return false;
        Row to = moved ? drop : null, was = held;
        held = drop = null;
        if (to == null || TalkFlow.same(to, was)) return true;
        tree.history.remember(tree);
        if (write.move(was.node(), to)) hand.pick(hand.row(was.node()), -1);
        return true;
    }

    boolean scroll(double mx, double my, double by) {
        if (!over(mx, my)) return false;
        scroll = Math.clamp(scroll - (int) (Math.signum(by) * 56), 0, Math.max(0, wide - (right - left)));
        return true;
    }

    // --- the picture ---

    void render(GuiGraphics g, double mx, double my, Laid plays) {
        g.fillGradient(left, top, right, top + HEIGHT, 0xFF151927, 0xFF0E111B);
        g.fill(left, top, right, top + 1, 0xFF2A3148);
        Put hot = held != null && moved ? null : card(mx, my), gap = held == null ? gap(mx, my) : null;
        g.enableScissor(left, top + 1, right, top + HEIGHT);
        g.pose().pushPose();
        g.pose().translate(left - scroll, 0, 0);
        for (Name n : names) {
            String s = Ui.fit(font, n.title, Math.max(n.w, 40));
            int color = n.color == Plan.GOLD ? Ui.gold() : Ui.mix(0xFF000000 | n.color, 0xFFFFFFFF, 0.35f);
            g.drawString(font, s, n.x + 1, top + 5, color, false);
            g.fill(n.x + font.width(s) + 5, top + 9, n.x + n.w, top + 10, Ui.fade(color, 0.3f));
        }
        for (Put p : puts) {
            if (p.x + p.w < scroll || p.x > scroll + right - left) continue;
            if (p.l == null) Lane.place(g, font, Icon.PLUS, I18n.get("mce.editor.talk.line"), p.x, top + HEAD + 2, p.x + p.w, top + HEIGHT - 5, p == hot);
            else card(g, p, p == hot, at(mx), my, plays != null && TalkFlow.same(plays.row(), p.l.row()));
            boolean here = held != null && moved && drop != null && p.under == drop;
            if (p == gap || here) {
                int x = p.x - GAP / 2;
                g.fill(x - 1, top + HEAD + 2, x, top + HEIGHT - 5, Ui.green());
                if (!here) {
                    g.fill(x - 6, top + 44, x + 5, top + 55, 0xFF10131E);
                    Icon.PLUS.draw(g, x - 5, top + 45, Ui.green());
                }
            }
        }
        g.pose().popPose();
        g.disableScissor();
        int room = right - left;
        if (wide > room) {
            int w = Math.max(20, room * room / wide), x = left + (room - w) * scroll / (wide - room);
            g.fill(x, top + HEIGHT - 3, x + w, top + HEIGHT - 1, Ui.fade(Ui.soft(), 0.6f));
        }
    }

    private void card(GuiGraphics g, Put p, boolean hot, double mx, double my, boolean plays) {
        Laid l = p.l;
        JsonObject n = l.node();
        Row r = l.row();
        boolean on = TalkFlow.same(r, hand.picked), part = r.kind() == Kind.PART;
        String who = l.line() ? DialogueGraph.text(n, "speaker") : "", error = part ? flow.say.nodes.error(r.node()) : null;
        int color = l.line() ? cast.color(who) : part ? NodeWords.color(n) : VIOLET;
        int x = p.x, y = top + HEAD + 2, x1 = x + p.w, y1 = top + HEIGHT - 5, head = x + 6;
        Lane.plate(g, x, y, x1, y1, color, on, hot || plays, error != null);
        if (plays) g.fill(x, y1 - 2, x1, y1, Ui.gold());
        if (l.line()) {
            cast.head(g, who, x + 5, y + 2, 11);
            head += 13;
            String to = DialogueGraph.text(n, "to");
            int room = p.w - 26 - (to.isEmpty() ? 0 : 22);
            g.drawString(font, Ui.fit(font, flow.say.person(who), room), head, y + 4, 0xFFFFFFFF, false);
            if (!to.isEmpty()) {
                Icon.PLAY.draw(g, x1 - 25, y + 3, 0xFFFFFFFF);
                cast.head(g, to, x1 - 14, y + 3, 9);
            }
        } else {
            Icon icon = part ? NodeWords.icon(n) : r.kind() == Kind.GOTO ? Icon.LEAD : r.kind() == Kind.OTHER ? Icon.BRANCH : Icon.TALK;
            icon.draw(g, x + 5, y + 3, 0xFFFFFFFF);
            String s = part ? NodeWords.type(n) : r.kind() == Kind.OTHER ? flow.say.nodes.condition(n) : Plan.say(r.kind() == Kind.GOTO ? "talk.goto" : "talk.reminder");
            g.drawString(font, Ui.fit(font, Plan.big(s), p.w - 22), x + 17, y + 4, 0xFFFFFFFF, false);
        }
        boolean chips = p.spots.stream().anyMatch(s -> s.act >= 0);
        String words = l.key() != null ? write.words(l.key()) : p.ways.isEmpty() ? l.mime() ? "" : told(l) : "";
        boolean none = l.key() != null && words.isBlank();
        var all = Ui.rows(font, none ? I18n.get("mce.editor.talk.empty") : words, p.w - 12);
        int most = !p.ways.isEmpty() ? 1 : chips ? 4 : 5;
        for (int i = 0; i < Math.min(most, all.size()); i++)
            g.drawString(font, all.get(i), x + 6, y + 18 + i * 10, none ? Ui.off() : on ? 0xFFFFFFFF : Ui.text(), false);
        for (int i = 0; i < p.ways.size(); i++) way(g, p, i, mx, my);
        for (Spot s : p.spots) if (s.act >= 0) chip(g, s, n, on && hand.act == s.act, s.has(mx, my), who);
        if (l.mime()) deeds(g, l, x + 6, y + 18, p.w - 12);
    }

    private String told(Laid l) {
        String s = l.bits().stream().map(TalkFlow.Bit::text).reduce((a, b) -> a + " " + b).orElse("");
        return s.equalsIgnoreCase(NodeWords.type(l.node())) ? "" : s; // its name says it all
    }

    private void way(GuiGraphics g, Put p, int i, double mx, double my) {
        Spot s = p.spots.get(i);
        Laid w = p.ways.get(i);
        boolean goes = i == Math.min(chosen.getOrDefault(w.row().node(), 0), p.ways.size() - 1), on = TalkFlow.same(w.row(), hand.picked);
        if (goes || s.has(mx, my)) g.fill(s.x, s.y, s.x + s.w, s.y + WAY - 1, Ui.fade(goes ? Ui.gold() : Ui.soft(), on ? 0.4f : 0.2f));
        String text = w.key() != null ? write.words(w.key()) : flow.say.nodes.way(w.row().way());
        g.drawString(font, Ui.fit(font, (i + 1) + ". " + (text.isBlank() ? "..." : text), s.w - 4), s.x + 2, s.y + 1, goes ? Ui.gold() : Ui.text(), false);
    }

    private void chip(GuiGraphics g, Spot s, JsonObject n, boolean on, boolean hot, String speaker) {
        JsonObject cue = DialogueGraph.list(n, "acts").get(s.act).getAsJsonObject();
        String who = DialogueGraph.text(cue, "who");
        int color = CuePieces.pause(cue) ? Ui.gold() : TalkWords.body(cue) ? cast.color(who.isEmpty() ? speaker : who) : 0xFF7FD3D0;
        g.fill(s.x, s.y, s.x + s.w, s.y + s.h, Ui.fade(color, on ? 0.5f : hot ? 0.36f : 0.2f));
        if (on) Ui.frame(g, s.x, s.y, s.x + s.w, s.y + s.h, Ui.gold());
        TalkWords.icon(cue).draw(g, s.x + 1, s.y + 1, color);
    }

    /** What is done between the lines, who and what, one below the other. */
    private void deeds(GuiGraphics g, Laid l, int x, int y, int room) {
        var acts = DialogueGraph.list(l.node(), "acts");
        for (int i = 0; i < Math.min(3, acts.size()); i++) {
            JsonObject cue = acts.get(i).getAsJsonObject();
            String who = DialogueGraph.text(cue, "who");
            boolean body = TalkWords.body(cue);
            if (body) cast.head(g, who, x, y + i * 11, 9);
            String words = flow.say.cue(cue, "nodes[" + l.row().node() + "].acts[" + i + "]");
            g.drawString(font, Ui.fit(font, words, room - (body ? 12 : 0)), x + (body ? 12 : 0), y + 1 + i * 11, Ui.text(), false);
        }
    }

    /** What the thing under the mouse is, in words, or null. */
    String told(double mx, double my) {
        Put p = card(mx, my);
        if (p == null || p.l == null) return null;
        for (Spot s : p.spots)
            if (s.act >= 0 && s.has(at(mx), my)) {
                JsonObject cue = DialogueGraph.list(p.l.node(), "acts").get(s.act).getAsJsonObject();
                String who = DialogueGraph.text(cue, "who");
                return (who.isEmpty() ? "" : flow.say.person(who) + ": ") + flow.say.cue(cue, "nodes[" + s.row.node() + "].acts[" + s.act + "]");
            }
        String error = p.l.row().kind() == Kind.PART ? flow.say.nodes.error(p.l.row().node()) : null;
        return error == null ? null : "! " + error;
    }
}
