package dev.mce.client.dialogue;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.VoteSign;
import dev.mce.runtime.anim.Typing;
import dev.mce.runtime.net.DialoguePayloads;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Dialogue box: typewriter text, speaker name in its colour, portrait, choices with disabled
 * reasons and a timer, history overlay. Does not pause the game (server ticks waits and timers).
 * Layout is computed in "virtual" pixels scaled by the client's textScale setting.
 */
public class DialogueScreen extends Screen {
    private static final int MARGIN = 12, WIDEST = 440;
    private static final int PAD = 15, SIDE = 19;
    private static final int PORTRAIT = 48;
    private static final int OPTION_H = 18;
    private static final int GAP = 6, LINE = 11;
    private static final int RISE = 6; // ticks the box needs to slide in

    protected final ClientDialogue client;
    protected DialoguePayloads.Line line;
    protected DialoguePayloads.Choice choice;
    private boolean lineSeen;
    protected boolean sent;
    protected boolean complete;
    private boolean history;
    protected int ticks;
    /** Ticks since the box opened; it does not move again for the next lines. */
    private int age;
    private int autoTicks;
    protected int timeoutLeft;
    protected String fullText = "";
    private Typing typing = new Typing("", 1, List.of());
    private int acted;
    /** The face is made of a skin when the line has no portrait image. */
    private ResourceLocation portrait, face;

    protected DialogueScreen(ClientDialogue client) {
        super(Component.translatable("mce.dialogue.title"));
        this.client = client;
    }

    protected void showLine(DialoguePayloads.Line p, boolean seen) {
        line = p;
        choice = null;
        lineSeen = seen;
        sent = false;
        complete = false;
        ticks = 0;
        autoTicks = 0;
        fullText = client.locale().text(p.textKey());
        typing = client.typing(p, fullText);
        client.letters.begin(p, fullText);
        acted = 0;
        portrait = p.portrait()
                .map(ResourceLocation::tryParse)
                .filter(DialogueScreen::exists)
                .orElse(null);
        face = portrait == null ? p.skin().map(client.faces()::texture).orElse(null) : null;
    }

    protected void showChoice(DialoguePayloads.Choice p) {
        choice = p;
        sent = false;
        timeoutLeft = p.timeoutTicks();
    }

    private static boolean exists(ResourceLocation texture) {
        return Minecraft.getInstance().getResourceManager().getResource(texture).isPresent();
    }

    /** The talk is over; a device the talk was held with may stay in the hand. */
    protected void over() {
        minecraft.setScreen(null);
    }

    private float scale() {
        return (float) client.config().textScale();
    }

    protected int visibleChars(float partial) {
        if (complete || line == null) return fullText.length();
        if (ticks + partial >= typing.end()) complete = true;
        return typing.letters(ticks + partial);
    }

    @Override
    public void tick() {
        ticks++;
        age++;
        if (choice != null) {
            if (timeoutLeft > 0) timeoutLeft--;
            return;
        }
        if (line == null || sent) return;
        if (!complete && typed()) client.letters.tick(typing.letters(ticks));
        int now = complete ? line.marks().size() : typing.passed(ticks);
        if (now > acted) client.acted(line.token(), acted = now);
        if (client.config().holdToSkip() && lineSeen && hasControlDown()) {
            complete = true;
            advance();
        } else if (complete && line.autoTicks() >= 0 && !client.speaking() && ++autoTicks >= line.autoTicks()) {
            advance();
        }
    }

    /** Whether the letters are seen coming; a message arrives as a whole. */
    protected boolean typed() {
        return true;
    }

    private void advance() {
        if (sent || line == null) return;
        sent = true;
        client.advance(line.token(), false);
    }

    protected void primary() {
        if (choice != null || line == null) return;
        if (!complete) complete = true;
        else advance();
    }

    protected boolean skippable() {
        return choice != null ? choice.skippable() : line != null && line.skippable();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (skippable()) client.advance(choice != null ? choice.token() : line.token(), true);
            return true;
        }
        if (key == GLFW.GLFW_KEY_H) {
            history = !history;
            return true;
        }
        // the continue key (R by default) works here too, as in walk-and-talk and scenes
        if (key == GLFW.GLFW_KEY_SPACE
                || key == GLFW.GLFW_KEY_ENTER
                || key == GLFW.GLFW_KEY_E
                || client.continueKey.matches(key, scan)) {
            primary();
            return true;
        }
        if (choice != null && key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            pick(key - GLFW.GLFW_KEY_1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        if (choice != null) {
            int row = optionAt(mx / scale(), my / scale());
            if (row >= 0) pick(row);
        } else {
            primary();
        }
        return true;
    }

    protected void pick(int row) {
        if (sent && client.vote == null || choice == null || row < 0 || row >= choice.options().size()) return;
        DialoguePayloads.Option o = choice.options().get(row);
        if (!o.enabled()) return;
        sent = true;
        for (dev.mce.data.model.Gesture g : dev.mce.data.model.Gesture.values())
            if (g.id.equals(o.by())) client.head.begin(g); // the body does what was picked
        client.choose(choice.token(), o.index());
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // the server closes the dialogue; Esc only asks to leave
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // keep the world visible: no blur, no dim
    }

    // --- layout (virtual pixels) ---

    private int vw() {
        return (int) (width / scale());
    }

    private int vh() {
        return (int) (height / scale());
    }

    private int left() {
        return Math.max(MARGIN, (vw() - WIDEST) / 2);
    }

    private int right() {
        return vw() - left();
    }

    private int boxHeight() {
        int text = lead() + (choice != null ? questionHeight() + optionRows() * OPTION_H - 2 : 4 * LINE - 4);
        return Math.max(PORTRAIT, text) + PAD * 2 + (choice != null && choice.timeoutTicks() > 0 ? 8 : 0);
    }

    /** The plate with the name hangs over the upper edge. */
    private int lead() {
        return named() ? 3 : 0;
    }

    private boolean named() {
        return line != null && line.speakerKey().isPresent();
    }

    /** What the player answers: the prompt, or the line said just before the choice. */
    private List<FormattedCharSequence> question() {
        String q = choice.promptKey().map(client.locale()::text).orElse(fullText);
        if (q.isEmpty()) return List.of();
        List<FormattedCharSequence> rows = font.split(Component.literal(q), right() - SIDE - textLeft());
        return rows.subList(0, Math.min(3, rows.size()));
    }

    private int questionHeight() {
        int rows = question().size();
        return rows == 0 ? 0 : rows * LINE + 4;
    }

    private int boxTop() {
        return vh() - MARGIN - boxHeight();
    }

    private int textLeft() {
        return left() + SIDE + (portrait != null || face != null ? PORTRAIT + PAD : 0);
    }

    private int optionsTop() {
        return boxTop() + PAD + lead() + questionHeight();
    }

    /** Short answers go in two columns. */
    private int columns() {
        int room = (right() - SIDE - textLeft() - GAP) / 2 - 38;
        return choice.options().size() > 1 && choice.options().stream().allMatch(o -> font.width(label(o)) <= room)
                ? 2
                : 1;
    }

    private int optionRows() {
        return Mth.positiveCeilDiv(choice.options().size(), columns());
    }

    /** Left, top, right, bottom of an answer. */
    private int[] option(int i) {
        int n = columns(), x = textLeft(), wide = (right() - SIDE - x - (n - 1) * GAP) / n;
        int x0 = x + i % n * (wide + GAP), y0 = optionsTop() + i / n * OPTION_H;
        return new int[] {x0, y0, x0 + wide, y0 + OPTION_H - 2};
    }

    private int optionAt(double x, double y) {
        if (choice == null) return -1;
        for (int i = 0; i < choice.options().size(); i++) {
            int[] b = option(i);
            if (x >= b[0] && x < b[2] && y >= b[1] && y < b[3]) return i;
        }
        return -1;
    }

    /** With the reason in it: players who choose with keys never hover. */
    protected String label(DialoguePayloads.Option o) {
        String label = client.locale().text(o.textKey());
        return !o.enabled() && o.reasonKey().isPresent()
                ? label + " - " + client.locale().text(o.reasonKey().get())
                : label;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float s = scale();
        g.pose().pushPose();
        g.pose().scale(s, s, 1f);
        float rise = Ui.settle((age + partial) / RISE);
        g.pose().translate(0, (1f - rise) * 14, 0);
        int top = boxTop(), left = left(), right = right(), bottom = vh() - MARGIN;
        Game.panel(g, left, top, right, bottom, rise);
        if (portrait != null || face != null && line != null) {
            int px = left + SIDE, py = top + (boxHeight() - PORTRAIT) / 2;
            Game.portrait(g, px, py, PORTRAIT, rise);
            if (portrait != null) g.blit(portrait, px, py, 0, 0, PORTRAIT, PORTRAIT, PORTRAIT, PORTRAIT);
            else Faces.draw(g, face, px, py, PORTRAIT, rise);
        }
        int x = textLeft(), y = top + PAD + lead(), wrap = right - SIDE - x;
        if (named()) {
            String name = client.locale().text(line.speakerKey().get());
            Game.plate(g, font, name, x - 4, top - 5, Ui.solid(line.speakerColor()), rise);
        }
        if (choice == null) renderLine(g, x, y, wrap, partial);
        else renderChoice(g, x, y, mouseX / s, mouseY / s);
        renderHints(g, right);
        if (history) renderHistory(g, right - left - SIDE * 2);
        g.pose().popPose();
    }

    private void renderLine(GuiGraphics g, int x, int y, int wrap, float partial) {
        String visible = fullText.substring(0, visibleChars(partial));
        for (FormattedCharSequence seq : font.split(Component.literal(visible), wrap)) {
            Game.words(g, font, seq, x, y, Game.text());
            y += LINE;
        }
        if (complete && !sent) {
            int bob = Math.round(Mth.sin(net.minecraft.Util.getMillis() / 220f));
            Sign.NEXT.draw(g, right() - SIDE - Sign.SIZE, vh() - MARGIN - PAD - Sign.SIZE + bob, 1);
        }
    }

    private void renderChoice(GuiGraphics g, int x, int y, double mx, double my) {
        for (FormattedCharSequence row : question()) {
            Game.words(g, font, row, x, y, Game.text());
            y += LINE;
        }
        int hovered = optionAt(mx, my);
        List<DialoguePayloads.Option> options = choice.options();
        for (int i = 0; i < options.size(); i++) {
            DialoguePayloads.Option o = options.get(i);
            int[] b = option(i);
            VoteSign vote = client.vote;
            boolean open = o.enabled() && (vote == null || vote.bright(o.index()) == 1);
            boolean lit = open && (vote != null && vote.decided() || i == hovered);
            GameButton.face(g, b[0], b[1], b[2], b[3], open, lit, false);
            int color = GameButton.words(open, lit), ty = b[1] + (b[3] - b[1] - Ui.INK) / 2;
            Game.words(g, font, String.valueOf(i + 1), b[0] + 13, ty, lit ? color : Game.muted());
            int voices = vote == null ? 0 : vote.width(font, o.index());
            Game.words(g, font, Ui.fit(font, label(o), b[2] - b[0] - 38 - voices), b[0] + 24, ty, color);
            if (voices > 0) vote.faces(g, font, o.index(), b[2] - 8, b[1] + 4, vote.bright(o.index()));
        }
        if (client.vote != null) client.vote.status(g, font, left() + 6, boxTop() - 13, 1);
        else if (choice.timeoutTicks() > 0) {
            float part = Mth.clamp(timeoutLeft / (float) choice.timeoutTicks(), 0f, 1f);
            int color = part < 0.3f ? Game.red() : Game.gold();
            Game.bar(g, textLeft(), right() - SIDE, vh() - MARGIN - PAD - 3, part, color, 1f);
        }
    }

    private void renderHints(GuiGraphics g, int right) {
        String key = Keys.label(client.continueKey);
        String hint = Component.translatable(skippable() ? "mce.dialogue.hint.leave" : "mce.dialogue.hint", key)
                .getString();
        g.drawString(
                font,
                hint,
                Game.endAbove(left(), right()) - font.width(hint),
                boxTop() - 13,
                Ui.fade(Game.bright(), 0.7f));
    }

    private void renderHistory(GuiGraphics g, int w) {
        List<ClientDialogue.Entry> entries = client.history();
        int bottom = boxTop() - 18, left = left() + SIDE;
        Game.panel(g, left(), MARGIN, right(), bottom);
        Game.words(g, font, title(), left, MARGIN + PAD, Game.gold());
        Game.rule(g, left, left + w / 2, MARGIN + PAD + 10, Game.line(), 1);
        int y = bottom - PAD;
        for (int i = entries.size() - 1; i >= 0; i--) {
            ClientDialogue.Entry e = entries.get(i);
            String prefix = e.speaker().isEmpty() ? "" : e.speaker() + ": ";
            List<FormattedCharSequence> rows = font.split(Component.literal(prefix + e.text()), w);
            y -= rows.size() * (font.lineHeight + 1) + 3;
            if (y < MARGIN + PAD + 14) break;
            int ry = y;
            for (FormattedCharSequence row : rows) {
                Game.words(g, font, row, left, ry, Game.text());
                ry += font.lineHeight + 1;
            }
        }
    }

    private static Component title() {
        return Component.translatable("mce.dialogue.history");
    }
}
