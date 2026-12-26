package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** A typewriter on a desk at night (D158): the question is typed on the sheet, wrong answers stay there struck out. */
final class CodeTyped extends CodeLook {
    // the same as in tools/code_desk.py
    private static final int CX = 480, KEYS_X = 254, KEYS_Y = 300, KEYS_W = 452, KEYS_H = 126, ROOF = 54, LINE = 212;
    private static final int[] ROWS = {333, 358, 383, 408};
    private static final int BAR_X = 390, BAR_Y = 429, BAR_W = 180, BAR_H = 14;
    private static final String[][] SETS = {
        {"1234567890", "ЙЦУКЕНГШЩЗХЇ", "ФІВАПРОЛДЖЄҐ", "ЯЧСМИТЬБЮ'-"}, {"1234567890", "QWERTYUIOP", "ASDFGHJKL'", "ZXCVBNM-"}
    };
    private static final int HIGH = 11, MOST = 4;

    private record Key(char sign, int x, int y) {}

    private record Row(FormattedCharSequence words, String signs, boolean wrong) {}

    private final String name;
    private final String question;
    private final List<Key> keys = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final StringBuilder typed = new StringBuilder();
    private final Random random = new Random();
    private final int n;
    private final int cell;
    private char down;
    private int held, strikes, spools, flash, age, asked;
    private boolean right;
    /** Where the carriage stands, and how far the sheet still has to go up. */
    private float shift, up;

    CodeTyped(CodeScreen of, String question) {
        super(of);
        this.question = question;
        n = Math.max(1, of.lock.length());
        cell = Math.clamp(244 / n, 6, 9);
        boolean latin = of.any()
                ? !Minecraft.getInstance().getLanguageManager().getSelected().equals("uk_ua")
                : of.lock.signs().indexOf('Q') >= 0 && of.lock.signs().indexOf('Ї') < 0;
        name = latin ? "keys_en_" : "keys_ua_";
        String[] set = SETS[latin ? 1 : 0];
        for (int r = 0; r < 4; r++)
            for (int i = 0; i < set[r].length(); i++) {
                double x = CX + (i - (set[r].length() - 1) / 2.0) * 29 + r % 2 * 6 - 3;
                keys.add(new Key(set[r].charAt(i), (int) Math.round(x), ROWS[r]));
            }
        shift = goal();
    }

    @Override
    boolean asks() {
        return true;
    }

    @Override
    String hint() {
        return "mce.code.typewriter";
    }

    private int ox() {
        return of.wide() / 2 - CX;
    }

    private int oy() {
        return -Math.round((CodeScreen.HIGH - of.high()) * 0.6f);
    }

    /** The carriage goes to the left with each sign, but never off the desk. */
    private float goal() {
        float half = n * cell / 2f;
        return (n / 2f - typed.length()) * cell * Math.min(1, 60 / half);
    }

    // --- the hand ---

    @Override
    void press(double mx, double my) {
        double x = mx - ox(), y = my - oy();
        Key k = at(x, y);
        if (k != null) push(k.sign);
        else if (bar(x, y)) push(' ');
    }

    private Key at(double x, double y) {
        for (Key k : keys) if (Math.hypot(x - k.x, y - k.y) < 13) return k;
        return null;
    }

    private static boolean bar(double x, double y) {
        return x >= BAR_X && x < BAR_X + BAR_W && y >= BAR_Y && y < BAR_Y + BAR_H;
    }

    /** A key gives way even when its sign cannot be in the answer. */
    private void push(char sign) {
        if (of.may(sign)) type(sign);
        else {
            sink(sign);
            MceSounds.play(SoundEvents.STONE_BUTTON_CLICK_ON, 1.5f, 0.25f);
        }
    }

    private void sink(char sign) {
        down = sign;
        held = 3;
    }

    @Override
    void type(char sign) {
        sink(sign);
        if (typed.length() >= n) { // the end of the line
            MceSounds.play(SoundEvents.STONE_BUTTON_CLICK_ON, 1.2f, 0.3f);
            return;
        }
        typed.append(sign);
        strikes = sign == ' ' ? 0 : 2;
        spools++;
        MceSounds.play(SoundEvents.TRIPWIRE_CLICK_ON, 1.5f + random.nextFloat() * 0.3f, 0.45f);
        MceSounds.play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.7f, 0.35f);
        if (typed.length() == n) MceSounds.play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.9f, 0.35f);
    }

    @Override
    void erase() {
        if (typed.isEmpty()) return;
        typed.setLength(typed.length() - 1);
        MceSounds.play(SoundEvents.STONE_BUTTON_CLICK_ON, 1.3f, 0.3f);
    }

    @Override
    String answer() {
        return typed.toString();
    }

    @Override
    void result(boolean right) {
        this.right = right;
        if (right) {
            MceSounds.play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 0.7f);
            return;
        }
        rows.add(new Row(null, typed.toString(), true));
        while (rows.size() > asked + MOST) rows.remove(asked);
        typed.setLength(0);
        up += HIGH;
        MceSounds.play(SoundEvents.LEVER_CLICK, 0.8f, 0.5f);
        MceSounds.play(SoundEvents.CHAIN_PLACE, 1.4f, 0.4f);
    }

    @Override
    void tick() {
        age++;
        if (held > 0) held--;
        if (strikes > 0) strikes--;
        if (flash > 0) flash--;
        else if (random.nextInt(420) == 0) flash = 7;
        if (age % 50 == 1) MceSounds.play(SoundEvents.WEATHER_RAIN_ABOVE, 0.7f, 0.12f);
    }

    // --- the picture ---

    @Override
    void render(GuiGraphics g, double mx, double my, float time, float ticks) {
        Font font = Minecraft.getInstance().font;
        if (asked == 0) {
            for (var row : Ui.rows(font, question, 236, 4)) rows.add(new Row(row, "", false));
            rows.add(new Row(FormattedCharSequence.EMPTY, "", false));
            asked = rows.size();
        }
        shift += (goal() - shift) * (1 - (float) Math.pow(0.5, ticks));
        up *= (float) Math.pow(0.7, ticks);
        int ox = ox(), oy = oy(), go = Math.round(shift);
        g.fill(0, 0, of.wide(), of.high(), 0xFF05060A);
        layer(g, "desk", ox, oy, CodeScreen.WIDE, CodeScreen.HIGH);
        for (int i = 0; i < 2; i++) // both spools turn
            piece(g, "spools", ox + CX - 161 + i * 264, oy + 257, (i * 4 + spools % 4) * 58, 0, 58, 58, 464, 58);
        layer(g, name + "up", ox + KEYS_X, oy + KEYS_Y, KEYS_W, KEYS_H);
        Key over = of.busy() ? null : at(mx - ox, my - oy);
        if (over != null) FarLook.glow(g, ox + over.x, oy + over.y, 15, 0xFFFFD9A0, 0.35f);
        g.drawManaged(() -> keys(g, font, ox, oy, mx - ox, my - oy));
        layer(g, "sheet", ox + CX - 175 + go, oy + 20, 390, 280);
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        g.drawManaged(() -> words(g, font, ox + CX + go, oy));
        g.pose().translate(0, 0, 20);
        if (strikes > 0) layer(g, "hit", ox + CX - 12, oy + 236 - strikes * 4, 24, 64);
        layer(g, "carriage", ox + CX - 290 + go, oy + 200, 580, 130);
        g.drawManaged(() -> rain(g, ox, oy, time));
        if (flash > 0) g.fill(0, 0, of.wide(), of.high(), Ui.fade(0xFF9CB8FF, flash % 3 == 0 ? 0.03f : flash * 0.018f));
        g.pose().popPose();
    }

    private void keys(GuiGraphics g, Font font, int ox, int oy, double mx, double my) {
        for (Key k : keys) {
            boolean deep = held > 0 && k.sign == down;
            int x = k.x - 14, y = k.y - 13;
            if (deep)
                piece(g, name + "down", ox + x, oy + y, x - KEYS_X, y - KEYS_Y, 29, 26, KEYS_W, KEYS_H);
            boolean can = of.may(k.sign);
            String s = String.valueOf(k.sign);
            int color = can ? 0xF0261A24 : 0x70261A24, tx = ox + k.x - (font.width(s) - 1) / 2, ty = oy + k.y - 4;
            g.drawString(font, s, tx, ty + (deep ? 1 : 0), color, false);
        }
        if (!of.busy() && bar(mx, my)) g.fill(ox + BAR_X + 4, oy + BAR_Y + 2, ox + BAR_X + BAR_W - 4, oy + BAR_Y + 12, 0x18FFE0B0);
    }

    /** Everything on the sheet, from the line under the types upwards. */
    private void words(GuiGraphics g, Font font, int cx, int oy) {
        of.only(g, 0, Math.max(0, oy + ROOF), of.wide(), oy + LINE + 10);
        int rise = Math.round(up), y = oy + LINE + rise;
        line(g, font, typed.toString(), cx, y, Tint.CODE_INK.now());
        for (int i = typed.length(); i < n; i++) { // so many signs are missing
            int x = cx + Math.round((i - n / 2f) * cell) + 1;
            g.fill(x, y + 8, x + cell - 2, y + 9, i == typed.length() && age % 20 < 11 ? Tint.CODE_INK.now() : 0x50241A2C);
        }
        if (right) g.fill(cx - n * cell / 2 - 3, y + 9, cx + n * cell / 2 + 3, y + 10, Tint.CODE_INK.now());
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row row = rows.get(i);
            y -= HIGH;
            if (row.words != null) g.drawString(font, row.words, cx - font.width(row.words) / 2, y, Tint.CODE_INK.now(), false);
            else if (row.wrong) {
                line(g, font, row.signs, cx, y, Tint.CODE_PALE.now());
                int half = row.signs.length() * cell / 2 + 3;
                g.fill(cx - half, y + 3, cx + half, y + 4, Tint.CODE_RED.now());
                g.fill(cx - half + 2, y + 5, cx + half - 3, y + 6, Ui.fade(Tint.CODE_RED.now(), 0.6f));
            }
        }
        g.disableScissor();
    }

    /** Each sign has the same room; some are struck a little weaker. */
    private void line(GuiGraphics g, Font font, String signs, int cx, int y, int color) {
        for (int i = 0; i < signs.length(); i++) {
            String s = signs.substring(i, i + 1);
            int x = cx + Math.round((i - n / 2f) * cell) + (cell - font.width(s) + 1) / 2;
            boolean weak = (signs.charAt(i) * 7 + i * 13) % 5 == 0;
            g.drawString(font, s, x, y, weak ? Ui.fade(color, 0.8f) : color, false);
        }
    }

    /** Drops run down the window; their shadows cross what the moon lights. */
    private void rain(GuiGraphics g, int ox, int oy, float time) {
        for (int i = 0; i < 26; i++) {
            float speed = 1.1f + i * 37 % 10 * 0.17f, way = time * speed + i * 91;
            int x = 640 + i * 53 % 300, y = Mth.floor(way % 600) - 30, wave = Mth.floor(Mth.sin(way * 0.05f + i) * 2);
            g.fill(ox + x + wave, oy + y, ox + x + wave + 1, oy + y + 5 + i % 5, 0x3C04060E);
            g.fill(ox + x + wave + 1, oy + y + 2, ox + x + wave + 2, oy + y + 5 + i % 5, 0x1CBFD4FF);
        }
    }
}
