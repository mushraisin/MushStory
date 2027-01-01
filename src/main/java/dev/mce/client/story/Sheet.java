package dev.mce.client.story;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.KitPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** A note laid out on sheets of one size (D42): long pages go on over the next sheet. */
public final class Sheet {
    public static final int HEAD = 26;
    private static final int PAD = 16, LINE = 10, FOOT = 18;

    /** What it is written on: the surface from top to bottom, its edge, the letters, the lines. */
    private record Surface(String part, int top, int bottom, int edge, int ink, int pale) {
        static Surface of(String look) {
            return switch (look) {
                case "stone" -> new Surface("stone", 0xFF5A5F69, 0xFF42464F, 0xFF2B2E35, 0xFFE9E7E0, 0xFFB4B7BF);
                case "screen" -> new Surface("screen", 0xFF0E1A16, 0xFF08110E, 0xFF2F6B55, 0xFF8FF0C2, 0xFF4E9A7C);
                default -> new Surface("letter", 0xFFF1E4C6, 0xFFDDC9A0, 0xFFAF9464, 0xFF3A2C1C, 0xFF8A7350);
            };
        }
    }

    private final Surface look;
    private final Component title;
    private final List<String> texts;
    private final String from;
    private List<List<FormattedCharSequence>> sheets = List.of(List.of());
    /** Which page of the note each sheet belongs to. */
    private final List<Integer> whose = new ArrayList<>();

    public Sheet(KitPayloads.Note note, UnaryOperator<String> text) {
        look = Surface.of(note.look());
        title = Component.literal(text.apply(note.title()));
        texts = note.pages().stream().map(text).toList();
        from = note.from().map(text).orElse("");
    }

    Component title() {
        return title;
    }

    public int pages() {
        return sheets.size();
    }

    /** Breaks the text into sheets of this size. */
    public void fit(Font font, int width, int height) {
        int rows = Math.max(3, (height - HEAD - FOOT - PAD) / LINE);
        List<List<FormattedCharSequence>> out = new ArrayList<>();
        whose.clear();
        for (int i = 0; i < texts.size(); i++) {
            List<FormattedCharSequence> all =
                    new ArrayList<>(font.split(Component.literal(texts.get(i)), width - 2 * PAD));
            if (i == texts.size() - 1 && !from.isEmpty()) {
                all.add(FormattedCharSequence.EMPTY);
                all.add(null); // the signature, on the right
            }
            for (int at = 0; at < Math.max(1, all.size()); at += rows) {
                out.add(all.subList(at, Math.min(all.size(), at + rows)));
                whose.add(i);
            }
        }
        sheets = out;
    }

    /** The page of the note this sheet belongs to. */
    public int page(int sheet) {
        return sheet < whose.size() ? whose.get(sheet) : 0;
    }

    /** The sheet a page of the note begins on. */
    public int first(int page) {
        return Math.max(0, whose.indexOf(page));
    }

    /** Whether the signature is at this height of a sheet. */
    public boolean signed(int sheet, double y) {
        int row = sheet < sheets.size() ? sheets.get(sheet).indexOf(null) : -1;
        return row >= 0 && y >= HEAD + 4 + row * LINE && y < HEAD + 4 + (row + 1) * LINE;
    }

    /** The height the longest sheet needs, so a short letter is a small piece of paper. */
    public int height() {
        int rows = sheets.stream().mapToInt(List::size).max().orElse(1);
        return HEAD + 4 + Math.max(4, rows) * LINE + (sheets.size() > 1 ? FOOT + 6 : PAD - 4);
    }

    /** Draws one sheet with its upper left corner at {@code x, y}. */
    public void render(GuiGraphics g, Font font, int x, int y, int w, int h, int page, float alpha) {
        if (!Game.part(g, look.part, x, y, x + w, y + h, alpha)) {
            g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, Ui.fade(look.top, alpha), Ui.fade(look.bottom, alpha));
            Ui.frame(g, x, y, x + w, y + h, Ui.fade(look.edge, alpha));
        }
        String name = Ui.fit(font, title.getString(), w - 2 * PAD);
        plain(g, font, Component.literal(name).getVisualOrderText(), x + (w - Ui.ink(font, name)) / 2, y + 12, alpha);
        Game.divide(g, x + w / 2, y + 24, 40, 0xFF000000 | look.pale, alpha);
        int row = y + HEAD + 4;
        for (FormattedCharSequence line : sheets.get(Math.min(page, sheets.size() - 1))) {
            if (line != null) plain(g, font, line, x + PAD, row, alpha);
            else {
                var sign = Component.literal(from).withStyle(Style.EMPTY.withItalic(true));
                plain(g, font, sign.getVisualOrderText(), x + w - PAD - font.width(sign), row, alpha);
            }
            row += LINE;
        }
        if (sheets.size() > 1) {
            String at = (page + 1) + " / " + sheets.size();
            g.drawString(font, at, x + (w - Ui.ink(font, at)) / 2, y + h - 16, Ui.text(look.pale, alpha), false);
        }
    }

    private void plain(GuiGraphics g, Font font, FormattedCharSequence s, int x, int y, float alpha) {
        g.drawString(font, s, x, y, Ui.text(look.ink, alpha), false);
    }
}
