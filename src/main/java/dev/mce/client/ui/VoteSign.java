package dev.mce.client.ui;

import dev.mce.client.MceSounds;
import dev.mce.runtime.net.VotePayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** What is seen of a vote (D204): faces of the others at the answers, how many have spoken, the time left. */
public final class VoteSign {
    private static final int FACE = 8, STEP = 10, MOST = 5, BAR = 46;

    private VotePayload now;
    private int left, most = 1, age;
    /** When each face came to its answer. */
    private final Map<UUID, Integer> came = new HashMap<>();

    private VoteSign(VotePayload p) {
        now = p;
    }

    /** What is shown after the word of the server; null when it is no vote any more. */
    public static VoteSign next(VoteSign was, VotePayload p) {
        if (p.of() < 2 && p.voices().isEmpty()) return null;
        VoteSign s = was == null || was.now.token() != p.token() ? new VoteSign(p) : was;
        s.take(p);
        return s;
    }

    private void take(VotePayload p) {
        for (VotePayload.Voice v : p.voices()) {
            if (now != p && now.voices().contains(v)) continue;
            came.put(v.who(), age);
            MceSounds.play(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.3f);
        }
        if (p.won() >= 0 && now.won() < 0) MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 0.7f);
        if (left <= 0 || p.left() > left || p.left() < left - 20) most = Math.max(1, p.left());
        left = p.left();
        now = p;
    }

    public int token() {
        return now.token();
    }

    public void tick() {
        age++;
        if (left > 0) left--;
    }

    public boolean decided() {
        return now.won() >= 0;
    }

    public boolean won(int answer) {
        return now.won() == answer;
    }

    /** What has not won goes back into the dark. */
    public float bright(int answer) {
        return decided() && !won(answer) ? 0.35f : 1;
    }

    private List<VotePayload.Voice> of(int answer) {
        return now.voices().stream().filter(v -> v.answer() == answer).toList();
    }

    /** Room the faces at an answer take. */
    public int width(Font font, int answer) {
        int n = of(answer).size();
        return n == 0 ? 0 : Math.min(n, MOST) * STEP + (n > MOST ? font.width("+" + (n - MOST)) + 3 : 0);
    }

    /** @param right where the row of faces ends, {@code y} its upper edge */
    public void faces(GuiGraphics g, Font font, int answer, int right, int y, float alpha) {
        List<VotePayload.Voice> all = of(answer);
        int x = right - width(font, answer) + 1;
        for (int i = 0; i < Math.min(all.size(), MOST); i++, x += STEP) {
            UUID who = all.get(i).who();
            float in = Mth.clamp((age - came.getOrDefault(who, 0)) / 4f, 0, 1);
            int up = y - Math.round((1 - in) * 5);
            var net = Minecraft.getInstance().getConnection();
            var info = net == null ? null : net.getPlayerInfo(who);
            g.fill(x - 1, up - 1, x + FACE + 1, up + FACE + 1, Ui.fade(won(answer) ? Game.gold() : 0xFF05070C, alpha));
            g.setColor(1, 1, 1, alpha);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            PlayerFaceRenderer.draw(g, info == null ? DefaultPlayerSkin.get(who) : info.getSkin(), x, up, FACE);
            g.setColor(1, 1, 1, 1);
        }
        if (all.size() > MOST) Game.words(g, font, "+" + (all.size() - MOST), x + 1, y, Ui.text(Game.soft(), alpha));
    }

    private String words() {
        return I18n.get(decided() ? "mce.vote.done" : "mce.vote.stands", now.voices().size(), now.of());
    }

    public int width(Font font) {
        return font.width(words()) + (timed() ? BAR + 8 : 0);
    }

    private boolean timed() {
        return left >= 0 && !decided();
    }

    /** How many have spoken, and the time beside it. */
    public void status(GuiGraphics g, Font font, int x, int y, float alpha) {
        g.fill(x - 4, y - 3, x + width(font) + 4, y + Ui.INK + 3, Ui.text(0xFF05070C, alpha * 0.45f));
        g.drawString(font, words(), x, y, Ui.text(decided() ? Game.gold() : Game.bright(), alpha));
        if (!timed()) return;
        int from = x + font.width(words()) + 8;
        float part = Mth.clamp(left / (float) most, 0, 1);
        Game.bar(g, from, from + BAR, y + Ui.INK / 2, part, part < 0.3f ? Game.red() : Game.gold(), alpha);
    }
}
