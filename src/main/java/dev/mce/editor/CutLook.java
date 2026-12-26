package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** How the scale of a scene looks (D184); where things are on it says {@link CutView}. */
final class CutLook {
    private final CutView v;

    CutLook(CutView v) {
        this.v = v;
    }

    /**
     * @param time the moment of the time mark
     * @param on what the mouse is over
     */
    void render(GuiGraphics g, Font font, double time, Picks picks, CutView.Hit on) {
        int floor = v.bottom, duration = SceneKeys.duration(v.tree.doc);
        g.fill(0, v.ruler(), v.width, floor, 0xFF10131D);
        int step = v.scale.step(), end = v.scale.x(duration);
        for (int t = v.scale.time(v.scale.left()) / step * step; v.scale.x(t) < v.scale.right(); t += step) {
            if (!v.scale.seen(v.scale.x(t))) continue;
            g.fill(v.scale.x(t), v.ruler() + 7, v.scale.x(t) + 1, floor, 0x1CFFFFFF);
        }
        g.enableScissor(0, v.first(), v.width, floor);
        for (CutView.Line l : v.lines)
            if (l.row().kind() != CutRows.Kind.CAMERA && l.y() < floor && l.y() + l.h() > v.first()) line(g, font, l, picks, on);
        g.disableScissor();
        g.enableScissor(v.names + 1, v.ruler(), v.width, v.ruler() + CutView.RULER + CutView.FILM + 1);
        g.fill(v.names, v.ruler(), v.width, v.ruler() + CutView.RULER + CutView.FILM + 1, 0xFF10131D);
        film(g, font, picks, on);
        g.disableScissor();
        head(g, font, v.lines.isEmpty() ? null : v.lines.getFirst(), on);
        g.fill(v.names, v.ruler(), v.names + 1, floor, Ui.line());
        if (end < v.width) g.fill(Math.max(end, v.names + 1), v.ruler(), v.width, floor, 0x70000000);
        numbers(g, font, step, end, v.scale.x(time));
        if (end > v.names && end < v.width) {
            g.fill(end - 1, v.ruler(), end + 1, floor, Ui.red());
            g.fill(end - 3, v.ruler(), end + 3, v.ruler() + 6, on.on() == CutView.On.END ? 0xFFFFFFFF : Ui.red());
        }
        for (Suggest.Option mark : Suggest.checkpoints(v.tree)) { // where ways through the scene start
            int x = v.scale.x(Math.round(Float.parseFloat(mark.label().replace("s", "")) * 20));
            if (x > v.names && x < v.width) g.fill(x, v.ruler() + CutView.RULER, x + 1, floor, 0x90000000 | Ui.blue() & 0xFFFFFF);
        }
        if (v.scale.guide >= 0) {
            int x = v.scale.x(v.scale.guide);
            for (int y = v.ruler() + CutView.RULER; y < floor; y += 4) g.fill(x, y, x + 1, y + 2, Ui.gold());
        }
        int all = v.down, seen = floor - v.first();
        for (CutView.Line l : v.lines) if (l.row().kind() != CutRows.Kind.CAMERA) all = Math.max(all, l.y() + l.h() + v.down - v.first());
        if (all > seen + 1) { // there is more above or below
            int h = Math.max(8, seen * seen / all), y = v.first() + (seen - h) * v.down / Math.max(1, all - seen);
            g.fill(v.width - 2, v.first(), v.width, floor, 0x30FFFFFF);
            g.fill(v.width - 2, y, v.width, y + h, Ui.gold());
        }
        int now = v.scale.x(time);
        if (now > v.names && now < v.width) CutPaint.now(g, font, now, v.ruler(), floor, time);
    }

    private void numbers(GuiGraphics g, Font font, int step, int end, int now) {
        g.enableScissor(v.names + 1, v.ruler(), v.width, v.ruler() + CutView.RULER);
        for (int t = Math.max(0, v.scale.time(v.scale.left()) / step * step - step); v.scale.x(t) < v.width; t += step) {
            int x = v.scale.x(t);
            for (int k = 1; k < 4; k++) g.fill(v.scale.x(t + step * k / 4.0), v.ruler() + 8, v.scale.x(t + step * k / 4.0) + 1, v.ruler() + 10, 0x40FFFFFF);
            g.fill(x, v.ruler() + 6, x + 1, v.ruler() + CutView.RULER, 0x60FFFFFF);
            String s = CutPaint.seconds(t, step);
            if (x + 2 < now + 12 && x + 2 + font.width(s) > now - 12) continue; // the flag of the time mark is there
            g.drawString(font, s, x + 2, v.ruler() + 1, x < end ? Ui.muted() : Ui.off(), false);
        }
        g.disableScissor();
    }

    private void film(GuiGraphics g, Font font, Picks picks, CutView.Hit on) {
        int y0 = v.ruler() + CutView.RULER, y1 = y0 + CutView.FILM;
        if (v.shots.isEmpty())
            g.drawString(font, I18n.get("mce.editor.cut.no_camera"), v.scale.left() + 2, y0 + 11, Ui.muted(), false);
        for (Shots.Shot s : v.shots) {
            int x0 = v.scale.x(s.from()), x1 = v.scale.x(s.till());
            if (x1 < v.names || x0 > v.width) continue;
            boolean whole = picks.are(s.keys()), hot = on.shot() == s && on.on() == CutView.On.SHOT;
            CutPaint.shot(g, font, v.pictures, s, ShotWords.of(v.tree, s), x0, x1, v.names, v.width, y0, y1, whole, hot);
            if (v.walls.of(s).bad()) wall(g, s, y0, x1);
        }
        if (v.lines.isEmpty()) return;
        for (CutRows.Item i : v.lines.getFirst().row().items()) {
            Shots.Shot s = Shots.with(v.tree.doc, i.key());
            if (s == null || s.still()) continue;
            boolean hot = on.item() != null && on.item().key() == i.key();
            CutPaint.point(g, v.pointX(s, i), y1 - CutView.FOOT + 0.5f, Ui.gold(), picks.has(i.key()), hot);
        }
        if (on.on() == CutView.On.BORDER) {
            int x = v.scale.x(on.shot().till());
            g.fill(x - 1, y0, x + 1, y1, 0xFFFFFFFF);
        }
    }

    /** The camera is inside of blocks for a while. */
    private void wall(GuiGraphics g, Shots.Shot s, int y0, int x1) {
        ShotWalls.Wall w = v.walls.of(s);
        int a = Math.max(v.names + 1, v.scale.x(w.from())), b = Math.max(a + 2, v.scale.x(w.till() + 1));
        g.fill(a, y0, b, y0 + 2, Ui.red());
        int x = Math.min(x1, v.width) - 12;
        if (x < Math.max(v.names, v.scale.x(s.from())) + 2) return;
        g.fill(x - 1, y0 + 2, x + 10, y0 + 13, 0xE0101018);
        Icon.WARNING.draw(g, x, y0 + 3, Ui.red());
    }

    private void head(GuiGraphics g, Font font, CutView.Line l, CutView.Hit on) {
        if (l == null) return;
        CutRows.Row r = l.row();
        boolean hot = on.row() != null && on.row().id().equals(r.id()), mine = !v.picked.isEmpty() && r.who().equals(v.picked);
        g.fill(0, l.y(), v.names, l.y() + l.h(), 0xFF171B29);
        if (mine) g.fill(0, l.y(), v.names, l.y() + l.h(), r.inner() ? 0x18F0C27B : Ui.picked());
        else if (hot) g.fill(0, l.y(), v.names, l.y() + l.h(), 0x10FFFFFF);
        if (mine && !r.inner()) g.fill(0, l.y(), 2, l.y() + l.h(), Ui.gold());
        int color = r.muted() ? Ui.off() : CutRows.color(r.kind()), mid = l.y() + Math.min(l.h(), CutView.FILM) / 2, x = r.inner() ? 24 : 14;
        if (r.kind() != CutRows.Kind.CAMERA) mid = l.y() + CutView.ROW / 2;
        if (CutView.arrow(r)) {
            boolean lit = hot && on.on() == CutView.On.ARROW;
            (v.rows.isOpen(r.who()) ? Icon.OPEN : Icon.CLOSED).draw(g, 3, mid - 4, lit ? Ui.gold() : Ui.soft());
        }
        CutRows.icon(r.kind()).draw(g, x, mid - 4, color);
        String name = Ui.fit(font, r.name(), v.names - x - 13 - (hot ? 12 : 2));
        g.drawString(font, name, x + 13, mid - 3, r.muted() ? Ui.off() : r.inner() ? Ui.soft() : Ui.text(), false);
        if (hot) Icon.PLUS.draw(g, v.names - 11, mid - 4, on.on() == CutView.On.PLUS ? 0xFFFFFFFF : Ui.green());
    }

    private void line(GuiGraphics g, Font font, CutView.Line l, Picks picks, CutView.Hit on) {
        CutRows.Row r = l.row();
        boolean mine = !v.picked.isEmpty() && r.who().equals(v.picked);
        g.fill(v.names, l.y() + l.h() - 1, v.width, l.y() + l.h(), 0x12FFFFFF);
        if (mine) g.fill(v.names, l.y(), v.width, l.y() + l.h() - 1, 0x0CF0C27B);
        int color = r.muted() ? Ui.off() : CutRows.color(r.kind()), lo = Integer.MAX_VALUE, hi = 0;
        List<CutRows.Item> items = r.items();
        for (int n = 0; n < items.size(); n++) {
            CutRows.Item i = items.get(n);
            if (CutView.dot(i)) {
                lo = Math.min(lo, i.from());
                hi = Math.max(hi, i.from());
                continue;
            }
            int x0 = v.scale.x(i.from()), x1 = v.end(l, n), y = v.y(l, n);
            if (x1 < v.names || x0 > v.width) continue;
            boolean hot = on.item() != null && on.item().key() == i.key(), have = picks.has(i.key());
            boolean bad = v.tree.errors.containsKey(SceneKeys.path(i.track(), i.number()));
            Icon icon = CutView.ends(i) ? Icon.CROSS : i.bar() && r.kind() != CutRows.Kind.DEEDS && r.kind() != CutRows.Kind.SOUND ? null : CutRows.icon(kind(r, i));
            int c = bad ? Ui.red() : CutView.ends(i) ? Ui.off() : color;
            if (i.type().equals("audio") && i.bar()) {
                CutPaint.sound(g, font, v, i, x0, x1 - 1, y, have, hot, c);
                if (i.key() == v.loud) SoundLine.render(g, v, v.loud, new SoundLine.Box(x0, x1 - 1, y, y + v.tall(i)), v.held);
                continue;
            }
            CutPaint.bar(g, font, x0, x1 - (i.bar() ? 1 : 0), y, y + CutView.ROW - 2, c, icon, i.words(), have, hot, CutEdit.stretches(i.key()));
        }
        int mid = l.bars() > l.y() ? l.y() + CutView.DOTS / 2 : l.y() + CutView.ROW / 2;
        if (hi > lo) g.fill(v.scale.x(lo), mid, v.scale.x(hi), mid + 1, 0x70000000 | color & 0xFFFFFF);
        for (CutRows.Item i : items) {
            if (!CutView.dot(i) || !v.scale.seen(v.scale.x(i.from()))) continue;
            boolean hot = on.item() != null && on.item().key() == i.key();
            boolean bad = v.tree.errors.containsKey(SceneKeys.path(i.track(), i.number()));
            int c = bad ? Ui.red() : i.key().has("free") || i.key().has("hidden") ? Ui.off() : color;
            CutPaint.point(g, v.scale.x(i.from()), mid + 0.5f, c, picks.has(i.key()), hot);
        }
        head(g, font, l, on);
    }

    private static CutRows.Kind kind(CutRows.Row r, CutRows.Item i) {
        if (r.kind() != CutRows.Kind.BODY) return r.kind();
        return i.type().equals("anim") ? CutRows.Kind.ANIM : CutRows.Kind.DEEDS;
    }
}
