package dev.mce.client.dialogue;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.VoteSign;
import dev.mce.runtime.anim.Typing;
import dev.mce.runtime.net.DialoguePayloads;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * "Walk and talk" presentation: lines and choices drawn above the hotbar while the player keeps
 * full control. Lines advance by themselves (or with the continue key); while a choice is open
 * the hotbar number keys pick an option instead of switching slots.
 */
final class HudDialogue {
    private static final int MAX_WIDTH = 360;
    private static final int ABOVE_HOTBAR = 62;
    private static final int PAD = 9;
    private static final int FACE = 24;
    private static final int OPTION_H = 17;

    private final ClientDialogue client;
    private final KeyMapping continueKey;
    private DialoguePayloads.Line line;
    private DialoguePayloads.Choice choice;
    private String fullText = "";
    private Typing typing = new Typing("", 1, List.of());
    private int acted;
    private final LastLines last = new LastLines();
    private int ticks;
    private int waited;
    private int timeoutLeft;
    private boolean complete;
    private boolean sent;
    /** Fades the box in and out; 0..1. */
    private float alpha;

    HudDialogue(ClientDialogue client, KeyMapping continueKey) {
        this.client = client;
        this.continueKey = continueKey;
    }

    boolean active() {
        return line != null || choice != null;
    }

    void showLine(DialoguePayloads.Line p) {
        boolean again = line != null && line.nodeKey().equals(p.nodeKey());
        if (line != null && !again)
            last.add(line.speakerKey().map(client.locale()::text).orElse(""), line.speakerColor(), fullText);
        line = p;
        choice = null;
        fullText = client.locale().text(p.textKey());
        typing = client.typing(p, fullText);
        client.letters.begin(p, fullText);
        acted = 0;
        ticks = 0;
        waited = 0;
        complete = false;
        sent = false;
    }

    void showChoice(DialoguePayloads.Choice p) {
        choice = p;
        timeoutLeft = p.timeoutTicks();
        sent = false;
    }

    void clear() {
        line = null;
        choice = null;
    }

    /** Nothing is said yet: somebody has to do something first. */
    private boolean waits() {
        return line != null && choice == null && typing.holds() && typing.letters(ticks) == 0;
    }

    void goOn(DialoguePayloads.GoOn p) {
        if (line != null && line.token() == p.token()) typing.goOn(p.mark(), ticks);
    }

    /** Client tick (before vanilla key handling, so number keys can be taken from the hotbar). */
    void tick() {
        alpha = Mth.clamp(alpha + (active() && !waits() ? 0.25f : -0.2f), 0f, 1f);
        last.tick();
        if (!active()) return;
        ticks++;
        if (choice != null) {
            if (timeoutLeft > 0) timeoutLeft--;
            KeyMapping[] slots = Minecraft.getInstance().options.keyHotbarSlots;
            for (int i = 0; i < slots.length; i++) {
                while (slots[i].consumeClick()) pick(i);
            }
            while (continueKey.consumeClick()) {
                // the continue key does nothing on a choice; drain it so it does not queue up
            }
            return;
        }
        while (continueKey.consumeClick()) {
            if (!complete && typing.holds()) ticks = Math.max(ticks, (int) Math.ceil(typing.stops()));
            else if (!complete) complete = true;
            else advance();
        }
        if (line == null) return; // a line said in passing goes away with the key
        if (ticks >= typing.end()) complete = true;
        if (!complete) client.letters.tick(typing.letters(ticks));
        int now = complete ? line.marks().size() : typing.passed(ticks);
        if (now > acted) client.acted(line.token(), acted = now);
        if (complete && !client.speaking() && ++waited >= readTicks()) advance();
    }

    /** How long a finished line stays: the pack's value, or enough time to read it. */
    private int readTicks() {
        if (line.autoTicks() >= 0) return line.autoTicks();
        return Math.max(40, fullText.length() * 4 / 3);
    }

    private void advance() {
        if (sent || line == null) return;
        if (line.token() == DialoguePayloads.PASSING) {
            clear();
            return;
        }
        sent = true;
        client.advance(line.token(), false);
    }

    private void pick(int row) {
        if (sent && client.vote == null || choice == null || row >= choice.options().size()) return;
        DialoguePayloads.Option o = choice.options().get(row);
        if (!o.enabled()) return;
        if (!o.by().isEmpty()) {
            client.head.play(row);
            return;
        }
        sent = true;
        client.choose(choice.token(), o.index());
    }

    private int visibleChars(float partial) {
        return complete ? fullText.length() : typing.letters(ticks + partial);
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (alpha < 0.05f || line == null && choice == null || mc.options.hideGui || choice != null && words() == 0)
            return;
        Font font = mc.font;
        float scale = (float) client.config().textScale();
        int sw = (int) (g.guiWidth() / scale);
        int sh = (int) (g.guiHeight() / scale);
        int width = Math.min(MAX_WIDTH, sw - 40);
        int left = (sw - width) / 2;

        List<FormattedCharSequence> rows;
        int rowsHeight;
        if (choice != null) {
            rows = List.of();
            rowsHeight = words() * OPTION_H - 2 + asked(font, width).size() * (font.lineHeight + 2);
        } else {
            String visible = fullText.substring(0, visibleChars(delta.getGameTimeDeltaPartialTick(false)));
            rows = font.split(Component.literal(visible), width - PAD * 4 - FACE * 2 - 8);
            rowsHeight = Math.max(1, rows.size()) * (font.lineHeight + 2) - 4; // to the foot of the last letters
        }
        boolean named = line != null && line.speakerKey().isPresent() && !client.head.on(); // there it stands above
        ResourceLocation face = line != null && choice == null
                ? line.skin().map(client.faces()::texture).orElse(null)
                : null;
        int lead = named ? 5 : 0, height = rowsHeight + PAD * 2 + lead, spare = -height;
        if (face != null) height = Math.max(height, FACE + 4 + PAD * 2);
        spare += height;
        int top = sh - (int) (ABOVE_HOTBAR / scale) - height;

        g.pose().pushPose();
        g.pose().scale(scale, scale, 1f);
        Game.slip(g, left, top, left + width, top + height, alpha);
        last.render(g, font, sw / 2, top - (named ? 12 : 3), width, alpha);
        int y = top + PAD + lead + spare / 2;
        if (face != null) {
            int fx = left + PAD + 3, fy = top + (height - FACE) / 2;
            Game.portrait(g, fx, fy, FACE, alpha);
            Faces.draw(g, face, fx, fy, FACE, alpha);
        }
        if (named) {
            String name = client.locale().text(line.speakerKey().get());
            Game.plate(
                    g, font, name, (sw - Ui.ink(font, name) - 22) / 2, top - 8, Ui.solid(line.speakerColor()), alpha);
        }
        if (choice == null) {
            for (FormattedCharSequence row : rows) {
                Game.centered(g, font, row, sw / 2f, y, Ui.text(Game.text(), alpha));
                y += font.lineHeight + 2;
            }
        } else renderChoice(g, font, left, y, width, top + height);
        renderHint(g, font, left + width, top + height + 3);
        if (choice != null && client.vote != null)
            client.vote.status(g, font, left + 4, top + height + 3, alpha * 0.9f);
        g.pose().popPose();
    }

    /** How many answers are said; the others are shown with the head (D123). */
    private int words() {
        return choice == null
                ? 0
                : (int) choice.options().stream().filter(o -> o.by().isEmpty()).count();
    }

    /** From the lower edge of the screen up to where something else may stand. */
    int above() {
        int up = client.camera().filming() ? 26 : ABOVE_HOTBAR;
        if (words() == 0) return up;
        int row = Minecraft.getInstance().font.lineHeight + 2;
        double high = words() * OPTION_H - 2 + PAD * 2 + (choice.promptKey().isPresent() ? row : 0);
        return up + (int) (high * client.config().textScale()) + 16;
    }

    /** The question, no more than two rows of it. */
    private List<FormattedCharSequence> asked(Font font, int width) {
        if (choice.promptKey().isEmpty()) return List.of();
        var rows = font.split(Component.literal(client.locale().text(choice.promptKey().get())), width - PAD * 2 - 4);
        return rows.subList(0, Math.min(2, rows.size()));
    }

    private void renderChoice(GuiGraphics g, Font font, int left, int y, int width, int bottom) {
        int x0 = left + PAD + 2, room = width - PAD * 2 - 4;
        for (FormattedCharSequence row : asked(font, width)) {
            Game.words(g, font, row, x0, y, Ui.text(Game.soft(), alpha));
            y += font.lineHeight + 2;
        }
        VoteSign vote = client.vote;
        for (int i = 0; i < choice.options().size(); i++) {
            DialoguePayloads.Option o = choice.options().get(i);
            if (!o.by().isEmpty()) continue;
            String label = client.locale().text(o.textKey());
            if (!o.enabled() && o.reasonKey().isPresent()) {
                label += " - " + client.locale().text(o.reasonKey().get());
            }
            float a = vote == null ? alpha : alpha * vote.bright(o.index());
            int x = x0 + Game.chip(g, font, String.valueOf(i + 1), x0, y + 3, o.enabled() ? a : a * 0.5f) + 6;
            int voices = vote == null ? 0 : vote.width(font, o.index()) + 4;
            int ink = !o.enabled() ? Game.off() : vote != null && vote.won(o.index()) ? Game.gold() : Game.text();
            Game.words(g, font, Ui.fit(font, label, x0 + room - x - voices), x, y + 3, Ui.text(ink, a));
            if (voices > 4) vote.faces(g, font, o.index(), x0 + room, y + 3, a);
            y += OPTION_H;
        }
        if (vote == null && choice.timeoutTicks() > 0) {
            float left01 = Mth.clamp(timeoutLeft / (float) choice.timeoutTicks(), 0f, 1f);
            Game.bar(g, left + 6, left + width - 6, bottom - 5, left01, Game.gold(), alpha);
        }
    }

    private void renderHint(GuiGraphics g, Font font, int right, int y) {
        if (choice == null && !complete && ticks >= typing.stops()) return; // nothing to hurry: somebody is on the way
        String words = choice != null
                ? I18n.get(choice.options().size() == 1 ? "mce.dialogue.hud.only" : "mce.dialogue.hud.choose", choice.options().size())
                : I18n.get("mce.dialogue.hud.next");
        int cap = choice != null ? 0 : Keys.width(font, continueKey) + 5, x = right - font.width(words) - cap;
        g.fill(x - 4, y - 2, right + 4, y + Ui.INK + 3, Ui.text(0xFF05070C, alpha * 0.45f)); // over a bright hand too
        if (cap > 0) Keys.draw(g, font, continueKey, x, y, alpha * 0.85f);
        g.drawString(font, words, x + cap, y, Ui.text(Game.bright(), alpha * 0.8f));
    }
}
