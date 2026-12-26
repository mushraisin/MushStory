package dev.mce.client.play;

import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** What was said, written down line by line, with the stamps the player has put on it (D159). */
final class InquirySheet {
    // the same as in tools/ask_room.py
    static final int LEFT = 379, FIRST = 339, LINE = 11, ROOM = 226;
    /** So wide are the words: the stamps come down beside them. So much stands between what was said. */
    private static final int WORDS = 142, GAP = 4;


    private static final class Row {
        final String words;
        final int ink;
        final boolean says;
        /** What the player made of it: null, true - believed, false - a lie. */
        Boolean stamp;
        /** It is known by now. */
        boolean lie;

        Row(String words, int ink, boolean says) {
            this.words = words;
            this.ink = ink;
            this.says = says;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private InkPrint yes, no;
    private float rise;

    void says(String words) {
        rows.add(new Row(words, Tint.INQUIRY_INK.now(), true));
    }

    /** @param verdict as {@code InquiryRun} calls it */
    void answers(String words, String verdict) {
        int ink = switch (verdict) {
            case "caught" -> Tint.INQUIRY_TRUTH.now();
            case "true", "proof" -> Tint.INQUIRY_ANGRY.now();
            default -> Tint.INQUIRY_OLD.now();
        };
        rows.add(new Row(words, ink, false));
        if (verdict.equals("caught") && rows.size() > 1) rows.get(rows.size() - 2).lie = true;
    }

    void stamp(boolean believed) {
        if (!rows.isEmpty()) rows.get(rows.size() - 1).stamp = believed;
    }

    /** Where the stamp comes down, from the left upper corner of the sheet. */
    int printX(boolean believed) {
        InkPrint p = believed ? yes : no;
        return LEFT + ROOM - (p == null ? 80 : p.width());
    }

    /**
     * @param name who is asked
     * @param shown so many letters of the last row are written
     * @param low where the sheet ends
     */
    void draw(GuiGraphics g, String name, int ox, int oy, int shown, int low, float ticks) {
        Font font = Minecraft.getInstance().font;
        if (yes == null) {
            yes = new InkPrint(Component.translatable("mce.inquiry.stamp.yes").getString(), 0x1E6A48, 11);
            no = new InkPrint(Component.translatable("mce.inquiry.stamp.no").getString(), 0xB01E28, 23);
        }
        g.drawString(font, name, ox + LEFT, oy + FIRST - LINE - 2, Tint.INQUIRY_OLD.now(), false);
        List<List<FormattedCharSequence>> all = new ArrayList<>();
        int tall = 0;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            // the words keep their places while they are being written
            all.add(Ui.rows(font, r.words, WORDS, 5));
            tall += all.get(i).size() * LINE + (r.says ? GAP : 0);
        }
        float to = Math.max(0, tall - Math.max(4 * LINE, low - oy - FIRST));
        rise += (to - rise) * (1 - (float) Math.pow(0.7, ticks));
        int y = oy + FIRST - Math.round(rise);
        List<int[]> prints = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            boolean last = i == rows.size() - 1;
            if (r.says && i > 0) y += GAP;
            int left = last ? shown : Integer.MAX_VALUE, top = y;
            for (FormattedCharSequence line : all.get(i)) {
                if (y >= oy + FIRST - 2 && left > 0) {
                    int w = font.width(line);
                    g.drawString(font, cut(line, left), ox + LEFT, y, i < rows.size() - 2 ? Ui.fade(r.ink, 0.75f) : r.ink, false);
                    if (r.lie) g.fill(ox + LEFT - 2, y + 4, ox + LEFT + w + 2, y + 5, Tint.INQUIRY_STRUCK.now());
                }
                left -= length(line);
                y += LINE;
            }
            if (r.stamp != null && top >= oy + FIRST - LINE) prints.add(new int[] {top, r.stamp ? 1 : 0});
        }
        g.flush();
        for (int[] p : prints) (p[1] == 1 ? yes : no).draw(g, ox + printX(p[1] == 1), p[0] - 7);
    }

    private static int length(FormattedCharSequence line) {
        int[] n = {0};
        line.accept((i, style, c) -> {
            n[0]++;
            return true;
        });
        return n[0];
    }

    private static FormattedCharSequence cut(FormattedCharSequence line, int most) {
        return to -> {
            int[] n = {0};
            return line.accept((i, style, c) -> n[0]++ >= most || to.accept(i, style, c));
        };
    }

    void close() {
        if (yes == null) return;
        yes.close();
        no.close();
    }
}
