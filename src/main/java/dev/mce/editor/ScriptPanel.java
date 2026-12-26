package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Under the settings of a scene: what happens in it, line by line; a click goes there (D77). */
final class ScriptPanel {
    private static final int WIDTH = KeyPanel.WIDTH, ROW = 12, HEAD = 18, TIME = 27;

    private final DocTree tree;
    private final BiConsumer<Integer, Integer> pick;
    private List<Script.Line> lines = List.of();
    /** What does not go the way it is written (D125); a click on their number shows only them. */
    private final Sense sense;

    private List<Script.Line> remarks = List.of();
    private boolean doubts;
    private int left, top, bottom, first;
    private int count = -1;
    private boolean stepped;
    private boolean on;
    /** The steps of the scene, seen here while the panel of steps is open. */
    private StepList steps;

    ScriptPanel(DocTree tree, BiConsumer<Integer, Integer> pick, Sense sense) {
        this.sense = sense;
        this.tree = tree;
        this.pick = pick;
    }

    void shows(StepPanel p) {
        steps = p.list;
        p.view.script = this;
    }

    void layout(int width, int top, int bottom, boolean on) {
        this.on = on && bottom - top > HEAD + 2 * ROW;
        if (!this.on) return;
        boolean list = steps.on() && !StepNotes.all(tree.doc).isEmpty();
        if (list != stepped) count = -1;
        stepped = list;
        remarks = sense.remarks();
        doubts &= !remarks.isEmpty();
        lines = doubts ? remarks : list ? steps.lines() : Script.of(tree);
        left = width - WIDTH - 3;
        this.top = top;
        this.bottom = Math.min(bottom, top + HEAD + Math.max(1, lines.size()) * ROW + 4);
        if (count >= 0 && lines.size() > count) first = lines.size(); // what was added is seen
        count = lines.size();
        first = Math.clamp(first, 0, Math.max(0, lines.size() - rows()));
    }

    private int rows() {
        return (bottom - top - HEAD - 4) / ROW;
    }

    private boolean over(double mx, double my) {
        return on && mx >= left && mx < left + WIDTH && my >= top && my < bottom;
    }

    private Script.Line at(double mx, double my) {
        int i = (int) Math.floor((my - top - HEAD) / ROW);
        return over(mx, my) && i >= 0 && i < rows() && i + first < lines.size() ? lines.get(i + first) : null;
    }

    boolean click(double mx, double my) {
        if (over(mx, my) && my < top + HEAD && !remarks.isEmpty()) {
            doubts = !doubts;
            first = 0;
            count = -1;
            return true;
        }
        Script.Line l = at(mx, my);
        if (l != null && l.track() < 0) return true;
        if (l != null && stepped && !doubts) steps.pick(l.track());
        else if (l != null) pick.accept(l.track(), l.key());
        return over(mx, my);
    }

    boolean scroll(double mx, double my, int by) {
        if (!over(mx, my)) return false;
        first += by;
        return true;
    }

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (!on) return;
        Ui.panel(g, left, top, left + WIDTH, bottom);
        String head = doubts ? "mce.editor.sense" : stepped ? "mce.editor.step.list" : "mce.editor.say";
        g.drawString(font, I18n.get(head), left + 6, top + 5, Ui.gold());
        if (!remarks.isEmpty()) badge(g, font, over(mx, my) && my < top + HEAD);
        if (lines.isEmpty()) g.drawString(font, I18n.get("mce.editor.say.none"), left + 6, top + HEAD, Ui.muted());
        Script.Line hot = at(mx, my);
        for (int i = 0; i < rows() && i + first < lines.size(); i++) {
            Script.Line l = lines.get(i + first);
            int y = top + HEAD + i * ROW;
            boolean now = stepped && !doubts && steps.now() == l.track();
            if (now) g.fill(left + 2, y - 1, left + WIDTH - 2, y + ROW - 1, Ui.picked());
            else if (l == hot) g.fill(left + 2, y - 1, left + WIDTH - 2, y + ROW - 1, Ui.HOVER);
            String at = String.format(Locale.ROOT, "%.1f", l.time() / 20f);
            g.drawString(font, at, left + TIME - 3 - font.width(at), y + 1, Ui.muted(), false);
            Script.Line about = remark(l);
            if (about != null && !doubts && !now)
                g.fill(left + TIME, y - 1, left + WIDTH - 5, y + ROW - 2, Ui.fade(Ui.red(), 0.2f));
            g.fill(
                    left + TIME,
                    y + 1,
                    left + TIME + 2,
                    y + ROW - 3,
                    about != null ? Ui.red() : CutRows.color(l.type()));
            String words = Ui.fit(font, l.words(), WIDTH - TIME - 12);
            g.drawString(font, words, left + TIME + 6, y + 1, l == hot || now ? Ui.gold() : Ui.text(), false);
        }
        int over = lines.size() - rows();
        if (over > 0) {
            int room = bottom - top - HEAD - 4, bar = Math.max(8, room * rows() / lines.size());
            int y = top + HEAD + (room - bar) * first / over;
            g.fill(left + WIDTH - 4, y, left + WIDTH - 2, y + bar, Ui.gold());
        }
        if (hot == null) return;
        Script.Line about = remark(hot);
        boolean cut = font.width(hot.words()) > WIDTH - TIME - 12;
        if (!cut && (about == null || about == hot)) return;
        List<FormattedCharSequence> tip = new ArrayList<>(font.split(Component.literal(hot.words()), 220));
        if (about != null && about != hot)
            tip.addAll(font.split(Component.literal(about.words()).withColor(Ui.red()), 220));
        g.renderTooltip(font, tip, (int) mx, (int) my);
    }

    /** What there is to say about a line, or null. */
    private Script.Line remark(Script.Line l) {
        if (stepped && !doubts) return null; // steps have numbers of their own
        for (Script.Line r : remarks) if (r.track() == l.track() && r.key() == l.key()) return r;
        return null;
    }

    /** How many remarks there are, or the way back from them. */
    private void badge(GuiGraphics g, Font font, boolean hot) {
        String n = "" + remarks.size();
        int w = font.width(n) + 16, x = left + WIDTH - w - 4;
        g.fill(x, top + 3, x + w, top + 15, hot ? Ui.HOVER : Ui.deep(0x70));
        (doubts ? Icon.BACK : Icon.WARNING).draw(g, x + 1, top + 4, Ui.red());
        g.drawString(font, n, x + 13, top + 5, Ui.red(), false);
    }
}
