package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.play.BoardStage.Card;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * The clues of a case (D85, D171): pull a thread from the nail of one to another, drag a thing to move it. The place is
 * {@link BoardStage}; here are its words, and the plate to look at it all anew.
 */
final class BoardScreen extends Screen {
    // as in tools/make_board.py and tools/make_plates.py
    private static final int SLIP = 200, PLATE = 180, PLATE_H = 36, LINE = 9;

    private final ClueBook book;
    private final BoardStage stage;
    private final String look;
    private final List<String> clues = new ArrayList<>();
    private final int wanted;
    private double grabX, grabY;
    private int age, told, found = -1, closing = -1;
    private boolean begun, leaves, asked;
    private AbstractButton check;

    BoardScreen(JsonObject o, String title, ClueBook book, BoardStage stage) {
        super(Component.literal(title));
        this.book = book;
        this.stage = stage;
        look = o.has("look") ? o.get("look").getAsString() : "rain";
        if (o.has("clues")) o.getAsJsonArray("clues").forEach(c -> clues.add(c.getAsString()));
        wanted = o.has("links") ? o.getAsJsonArray("links").size() : 0;
        news(o);
    }

    void news(JsonObject o) {
        List<BoardStage.Thread> now = new ArrayList<>();
        o.getAsJsonArray("made").forEach(t -> now.add(new BoardStage.Thread(
                t.getAsJsonArray().get(0).getAsString(), t.getAsJsonArray().get(1).getAsString())));
        stage.made = now;
        found = o.get("found").getAsInt();
        if (found < 0) told = 0; // other threads than those that were looked at
        boolean solved = o.get("solved").getAsBoolean();
        if (asked && (found >= 0 || solved)) {
            stage.look(solved ? wanted : found);
            told = 110;
        }
        asked = false;
        if (solved) finish();
    }

    /** All is clear: the threads shine for a while, then the story goes on. */
    void finish() {
        if (closing >= 0) return;
        closing = 64;
        stage.done = true;
        told = 0;
    }

    @Override
    protected void init() {
        if (!begun) stage.open(look, clues, wanted);
        begun = true;
        check = addRenderableWidget(new Plate());
    }

    // --- the hand ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        stage.point(mx / width, my / height);
        Card c = stage.at();
        if (c == null || closing >= 0 || stage.seen() < 0.5f) return false;
        stage.cards.remove(c); // on top of the others
        stage.cards.add(c);
        if (button == 0 && stage.known(c) && stage.atNail(c)) {
            stage.from = c;
            MceSounds.play(SoundEvents.WOOL_PLACE, 1.4f, 0.6f);
        } else {
            stage.moved = c;
            grabX = c.x - stage.hand.x;
            grabY = c.y - stage.hand.y;
            MceSounds.play(SoundEvents.LEASH_KNOT_PLACE, 1.3f, 0.4f);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (stage.moved == null) return super.mouseDragged(mx, my, button, dx, dy);
        stage.point(mx / width, my / height);
        stage.move(stage.moved, stage.hand.x + grabX, stage.hand.y + grabY);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        stage.point(mx / width, my / height);
        Card to = stage.at(), a = stage.from;
        stage.moved = null;
        stage.from = null;
        if (a == null || to == a || !stage.known(to)) return super.mouseReleased(mx, my, button);
        JsonObject o = new JsonObject();
        o.addProperty("a", a.id);
        o.addProperty("b", to.id);
        PlayView.send("board", o);
        MceSounds.play(SoundEvents.WOOL_PLACE, 1, 0.6f);
        return true;
    }

    private void check() {
        JsonObject o = new JsonObject();
        o.addProperty("check", true);
        asked = true;
        PlayView.send("board", o);
    }

    @Override
    public void tick() {
        age++;
        if (told > 0) told--;
        if (closing == 44) MceSounds.play(SoundEvents.PLAYER_LEVELUP, 1.2f, 0.5f);
        if (closing > 0 && --closing == 0) onClose();
        check.active = closing < 0 && !asked && !stage.dark() && !stage.made.isEmpty();
        if (stage.on()) stage.hum(age);
        if (leaves && !stage.on()) super.onClose();
    }

    @Override
    public void onClose() {
        leaves = true;
        stage.leave();
    }

    @Override
    public void removed() {
        stage.leave();
    }

    // --- the words ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        stage.point(mx / (double) width, my / (double) height);
        float a = stage.seen();
        stage.over = stage.moved != null ? stage.moved : a < 0.5f || closing >= 0 || check.isHovered() ? null : stage.at();
        if (a <= 0.02f) return;
        LitPaint p = new LitPaint(stage, 1);
        for (Card c : stage.cards) if (c != stage.over) words(g, p, c, a);
        if (stage.over != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 40);
            words(g, p, stage.over, a);
            g.pose().popPose();
        }
        check.setPosition(Math.round(stage.label()[0]) - check.getWidth() / 2, Math.round(stage.label()[1]) - PLATE_H / 2);
        super.render(g, mx, my, partial);
        if (!title.getString().isEmpty()) {
            String s = Ui.fit(font, title.getString(), width - 120);
            Game.heading(g, font, s, width / 2, 12, Math.max(90, font.width(s) / 2 + 44), Ui.fade(Game.text(), a));
        }
        String s = null;
        float seen = 0;
        if (told > 0 && !stage.dark()) {
            s = I18n.get("mce.board.found", found, wanted);
            seen = Math.min(1, (told - partial) / 10);
        } else if (stage.made.isEmpty() && stage.from == null) {
            s = I18n.get("mce.board.how");
            seen = Mth.clamp((age - 30 + partial) / 10, 0, 1);
        }
        if (s != null && seen * a > 0.05f)
            Game.centered(g, font, Ui.fit(font, s, width - 40), width / 2f, height - 18, Ui.fade(0xFFF2EAD8, seen * a));
    }

    /** What a clue says: on a slip below it, or on its own sheet. */
    private void words(GuiGraphics g, LitPaint p, Card c, float a) {
        ClueBook.Clue clue = book.all.get(c.id);
        if (clue == null || clue.text().isEmpty()) return;
        boolean page = clue.item().isEmpty() && book.photos.of(c.id) == null, over = c == stage.over;
        int cell = (int) (stage.wideOf() * stage.dots(BoardStage.WALL)), room = Math.min(cell - 6, BoardStage.WORDS) - 8;
        if (over) room = Math.max(room, BoardStage.WORDS - 8);
        int tall = (int) (stage.highOf() * stage.dots(BoardStage.WALL));
        int most = over ? 6 : Math.max(1, page ? (tall - 18) / LINE : Math.min(3, (int) (tall * 0.42f) / LINE));
        List<FormattedCharSequence> lines = Game.rows(font, clue.text(), room, Math.min(6, most));
        int n = Math.min(Math.min(6, most), lines.size()), wide = 0;
        for (int i = 0; i < n; i++) wide = Math.max(wide, font.width(lines.get(i)));
        float[] at = page ? stage.sheet(c) : stage.words(c);
        int cx = Math.round(at[0]), y = Math.round(at[1]);
        if (page) y += Math.max(0, (tall - 26 - n * LINE) / 2);
        else {
            int h = n * LINE + 8, w = Math.max(30, wide + 14);
            y -= over ? Math.min(h, 3 * LINE + 8) : h; // a longer one goes down, the thing stays to be seen
            p.strip(g, slip(n), cx - w / 2, y, w, h, SLIP, 2, a);
            y += 4;
        }
        int ink = Ui.fade(p.tint(Tint.BOARD_INK.now(), cx, y + n * LINE / 2f, 0.8f), a);
        g.pose().pushPose();
        g.pose().translate(0, 0, 2);
        for (int i = 0; i < n; i++)
            g.drawString(font, lines.get(i), cx - font.width(lines.get(i)) / 2, y + 1 + i * LINE, ink, false);
        g.pose().popPose();
    }

    private static ResourceLocation slip(int lines) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/board/slip_" + Math.max(1, lines) + ".png");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** It hangs on the front below the candles. */
    private final class Plate extends AbstractButton {
        private final ResourceLocation picture = ResourceLocation.fromNamespaceAndPath(
                "mce",
                "textures/gui/shop/" + (look.equals("cabin") ? "wagon" : look.equals("candles") ? "jars" : "hold") + "/name.png");

        Plate() {
            super(0, 0, Math.max(96, font.width(Component.translatable("mce.board.check")) + 40), PLATE_H, Component.translatable("mce.board.check"));
        }

        @Override
        public void onPress() {
            check();
        }

        @Override
        public void playDownSound(SoundManager sounds) {}

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            float a = stage.seen();
            boolean lit = active && isHoveredOrFocused();
            LitPaint p = new LitPaint(stage, lit ? 1.6f : 1);
            p.strip(g, picture, getX(), getY(), width, PLATE_H, PLATE, 2, a);
            int ink = active ? lit ? 0xFFFFFFFF : 0xFFE6DECC : 0xFF8C877E;
            Game.centered(g, font, getMessage().getVisualOrderText(), getX() + width / 2f, getY() + 14, Ui.fade(ink, a));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
