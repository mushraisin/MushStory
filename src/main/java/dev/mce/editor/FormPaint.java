package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/** How the lines of a form look (D53). */
record FormPaint(FormView form) {
    /** The value of a line in words. */
    String shown(Form.Line l) {
        DocTree.Row r = l.row();
        return switch (l.sort()) {
            case OFFER -> Offers.words(form.tree, r);
            case FIELD, SPOT, STANDS ->
                form.spots.spots.of(r).map(Spots.Spot::words).orElseGet(() -> form.values.text(r));
            case IF -> form.values.condition(r.value());
            case PIECE -> form.values.gist(r.value().getAsJsonObject(), r.path());
            case HEAD -> {
                boolean folded = r.value().isJsonArray() && form.tree.collapsed.contains(r.path());
                yield folded ? String.valueOf(r.value().getAsJsonArray().size()) : "";
            }
            case KIND -> EditorText.value(Form.kindOf(r), Form.kind(r));
            default -> "";
        };
    }

    /** What is wrong in a line, or in what is folded under it. */
    String error(Form.Line l) {
        String path = l.row().path();
        switch (l.sort()) {
            case MORE, ADD, AND, SWAP, NOT, ANY, KIND, OFFER, STANDS -> {
                return null;
            }
            default -> {}
        }
        String own = form.tree.errors.get(path);
        if (own == null && l.sort() == Form.Sort.FIELD && form.values.gone(l.row())) return net.minecraft.client.resources.language.I18n.get("mce.editor.gone");
        if (own != null || !form.tree.collapsed.contains(path)) return own;
        for (var e : form.tree.errors.entrySet()) if (e.getKey().startsWith(path)) return e.getValue();
        return null;
    }

    /** The words of a field in full, when some of them do not fit or explain it. */
    void words(GuiGraphics g, Form.Line l, int mx, int my) {
        if (l.sort() != Form.Sort.FIELD && l.sort() != Form.Sort.HEAD) return;
        String all = FormWords.whole(form.tree, l.row());
        int room = form.middle() - (form.left + 16 + l.depth() * 10) - 4;
        boolean cut = l.sort() == Form.Sort.FIELD && form.font.width(l.label()) > room;
        if (all == null || all.equals(FormWords.brief(all)) && !cut) return;
        g.renderTooltip(form.font, form.font.split(FormattedText.of(all), 190), mx, my);
    }

    void line(GuiGraphics g, Form.Line l, int y, int h, boolean hot, boolean typing, int mx) {
        int x = form.left + 16 + l.depth() * 10, right = form.right, middle = form.middle();
        if (error(l) != null) g.fill(form.left + 2, y - 2, right - 4, y + h - 2, Ui.BAD);
        if (hot) g.fill(form.left + 2, y - 2, right - 4, y + h - 2, Ui.HOVER);
        boolean piece = l.sort() == Form.Sort.PIECE, head = l.sort() == Form.Sort.HEAD;
        switch (l.sort()) {
            case MORE, ADD, AND, SWAP -> {
                (l.sort() == Form.Sort.SWAP ? Icon.TURN : Icon.PLUS).draw(g, x - 11, y, l.sort() == Form.Sort.MORE ? Ui.muted() : Ui.green());
                g.drawString(form.font, l.label(), x + 1, y + 1, hot ? Ui.text() : Ui.soft(), false);
                return;
            }
            case HEAD, PIECE, IF, SPOT -> {
                boolean folded = form.tree.collapsed.contains(l.row().path());
                (folded ? Icon.CLOSED : Icon.OPEN).draw(g, x - 11, y, hot ? Ui.gold() : Ui.muted());
            }
            default -> {}
        }
        int room = piece || head ? right - x - 60 : middle - x - 4,
                ink = head ? Ui.gold() : piece ? Ui.blue() : Ui.soft();
        String label = Ui.fit(form.font, l.label(), room);
        g.drawString(form.font, label, x, y + 1, ink, false);
        if (head) Ui.rule(g, x + form.font.width(label) + 6, right - 40, y + 4, Ui.gold(), 0.45f);
        if (!typing) value(g, l, piece ? Math.max(middle, x + form.font.width(label) + 6) : middle, y, h);
        form.icons.draw(g, l, y, hot, mx);
    }

    private void value(GuiGraphics g, Form.Line l, int x, int y, int h) {
        boolean field = l.sort() == Form.Sort.FIELD;
        if (l.sort() == Form.Sort.NOT || l.sort() == Form.Sort.ANY || field && Form.flag(l)) {
            boolean on = switch (l.sort()) {
                case NOT -> Conditions.turned(l.row().value());
                case ANY -> "any".equals(Conditions.group(l.row().value()));
                default -> l.row().value().getAsBoolean();
            };
            toggle(g, x + 2, y, on);
            return;
        }
        boolean spot = l.sort() == Form.Sort.SPOT || l.sort() == Form.Sort.STANDS, offer = l.sort() == Form.Sort.OFFER;
        boolean framed = field || spot || l.sort() == Form.Sort.KIND;
        if (framed || offer) Ui.inset(g, x, y - 2, form.right - 34, y + h - 3);
        Integer color = framed && !spot ? FormValues.color(l.row()) : null;
        if (color != null) {
            g.fill(x + 4, y, x + 13, y + h - 5, color);
            x += 13;
        }
        String s = shown(l);
        int edge = form.icons.edge(l);
        if (framed || offer) edge = Math.min(edge, form.right - 40); // stays in its box
        var at = field || spot ? form.spots.spots.of(l.row()) : java.util.Optional.<Spots.Spot>empty();
        if (at.isPresent() && at.get().block() != null) {
            thing(g, Spots.thing(at.get().block()), x + 4, y - 1);
            x += 14;
        }
        if (field && at.isEmpty() && l.row().value().isJsonPrimitive()) {
            var icon = ThingShelf.icon(
                    Suggest.source(form.tree, l.row()), l.row().value().getAsString());
            if (!icon.isEmpty()) {
                thing(g, icon, x + 4, y - 1);
                x += 14;
            }
        }
        int ink = l.sort() == Form.Sort.PIECE || offer ? Ui.muted() : s.equals("...") ? Ui.off() : Ui.text();
        if (field && s.equals(net.minecraft.client.resources.language.I18n.get("mce.editor.offer"))) ink = Ui.gold();
        if (at.isPresent() && !at.get().ok()) ink = l.sort() == Form.Sort.STANDS ? Ui.gold() : Ui.red();
        if (h == FormView.ROW) {
            g.drawString(form.font, Ui.fit(form.font, s, edge - x), x + 4, y + 1, ink, false);
            return;
        }
        int row = 0;
        for (FormattedCharSequence part : form.font.split(FormattedText.of(s), form.right - 44 - form.middle()))
            if (row < FormView.WORDS) g.drawString(form.font, part, x + 4, y + 1 + FormView.LINE * row++, ink, false);
    }

    /** A block as small as a line. */
    private static void thing(GuiGraphics g, net.minecraft.world.item.ItemStack thing, int x, int y) {
        if (thing.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.6875f, 0.6875f, 0.6875f);
        g.renderItem(thing, 0, 0);
        g.pose().popPose();
    }

    /** How far the form is scrolled. */
    void bar(GuiGraphics g, int height, int room, int scroll) {
        if (height <= room) return;
        int all = form.bottom - form.top - 4, bar = Math.max(12, all * all / height);
        int at = form.top + 2 + (all - bar) * scroll / Math.max(1, height - room);
        g.fill(form.right - 3, at, form.right - 1, at + bar, Ui.fade(Ui.gold(), 0.7f));
    }

    static void toggle(GuiGraphics g, int x, int y, boolean on) {
        Ui.disc(g, x + 4.5f, y + 4.5f, 4.5f, on ? Ui.gold() : Ui.off());
        Ui.disc(g, x + 13.5f, y + 4.5f, 4.5f, on ? Ui.gold() : Ui.off());
        g.fill(x + 4, y, x + 14, y + 9, on ? Ui.gold() : Ui.off());
        Ui.disc(g, on ? x + 13.5f : x + 4.5f, y + 4.5f, 3.2f, Ui.deep(0xFF));
    }

    /** A value of a panel beside the picture. */
    static void value(GuiGraphics g, Font font, int x, int y, int w, String text, boolean typing) {
        Ui.inset(g, x, y + 1, x + w, y + 13);
        if (typing) Ui.frame(g, x, y + 1, x + w, y + 13, Ui.gold());
        g.drawString(font, Ui.fit(font, text, w - 3), x + 2, y + 3, typing ? Ui.gold() : Ui.text(), false);
    }
}
