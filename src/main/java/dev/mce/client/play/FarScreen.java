package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.dialogue.DialogueScreen;
import dev.mce.client.ui.Covers;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.DialoguePayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * A radio, a phone or a mirror before the player (D105). Without a talk it shows who can be reached; a talk that comes is
 * shown by the same screen. Words of a radio and a mirror stand on a panel beside it, a phone has them in itself.
 */
abstract class FarScreen extends DialogueScreen implements Covers {
    private static final int LINE = 12, RISE = 9;

    protected final FarView view;
    protected final String by;
    protected FarLook look;
    /** Who wants to talk; the device goes away after that. */
    protected final FarContact call;

    protected int age;
    /** What was asked for and has not come yet. */
    protected int asked;

    FarScreen(FarView view, String by, String look, FarContact call) {
        super(view.tools.talks());
        this.view = view;
        this.by = by;
        this.look = FarLook.of(by, look);
        this.call = call;
    }

    protected List<FarContact> people() {
        return call != null ? List.of(call) : view.people(by);
    }

    protected boolean talks() {
        return line != null || choice != null;
    }

    // --- the talk ---

    /** The player has found them and the talk begins. */
    protected void connect(FarContact c) {
        if (asked > 0 || talks()) return;
        asked = 40;
        JsonObject o = new JsonObject();
        if (c.calls()) {
            o.addProperty("name", by);
            o.addProperty("talk", true);
            PlayView.send("call", o);
        } else {
            o.addProperty("name", by);
            o.addProperty("talk", c.index());
            PlayView.send("device", o);
        }
    }

    @Override
    protected void over() {
        line = null;
        choice = null;
        asked = 0;
        if (call != null) minecraft.setScreen(null);
    }

    private void leave() {
        if (call != null && !talks()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", by);
            o.addProperty("drop", true);
            PlayView.send("call", o);
        }
        minecraft.setScreen(null);
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        if (asked > 0) asked--;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (talks()) return key == GLFW.GLFW_KEY_H || super.keyPressed(key, scan, mods);
        if (key == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key, scan)) leave();
        return true;
    }

    // --- where all is ---

    /** One dot of the picture on the screen: as large as there is room for, always whole pixels. */
    protected float dot() {
        double real = minecraft.getWindow().getGuiScale();
        double most = Math.min(height / (look.h + 3.0), width * 0.565 / look.w);
        return (float) (Math.max(1, Math.floor(most * real + 0.01)) / real);
    }

    protected int wide() {
        return Math.round(look.w * dot());
    }

    protected int high() {
        return Math.round(look.h * dot());
    }

    protected abstract int left();

    protected abstract int top();

    /** The mouse in dots of the picture. */
    protected double across(double mx) {
        return (mx - left()) / dot();
    }

    protected double down(double my) {
        return (my - top()) / dot();
    }

    /** Only this part of the picture is drawn on, in its dots. */
    protected void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        float d = dot();
        int x = left(), y = top() + slid;
        g.enableScissor(Math.round(x + x0 * d), Math.round(y + y0 * d), Math.round(x + x1 * d), Math.round(y + y1 * d));
    }

    /** So far it is still below its place. */
    private int slid;

    /** Where the words stand. */
    protected int words() {
        return left() + wide() + 26;
    }

    /** How wide the place for them is. */
    protected int space() {
        return width - words() - 20;
    }

    /** As wide as the words may be, in their own dots; they are as large as those of the picture. */
    private int room() {
        return Math.round(space() / dot());
    }

    /** Words in the middle of the height, not at the lower edge. */
    protected boolean centred() {
        return false;
    }

    /** Whether the words are beside it, not in it. */
    protected boolean beside() {
        return true;
    }

    // --- the picture ---

    /** The room, and whoever is far away. */
    protected abstract void room(GuiGraphics g, float alpha, float partial);

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float t = Ui.settle((age + partial) / RISE);
        g.fill(0, 0, width, height, 0xFF04060C);
        room(g, t, partial);
        slid = Math.round((1 - t) * (height - top()) * 0.4f);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(left(), top() + slid, 0);
        pose.scale(dot(), dot(), 1);
        device(g, 0, 0, (int) Math.floor(across(mx)), (int) Math.floor(down(my)), partial);
        g.flush();
        pose.popPose();
        pose.pushPose();
        pose.translate(words(), 0, 0);
        pose.scale(dot(), dot(), 1);
        if (beside()) say(g, t, mx, my, partial);
        g.flush();
        pose.popPose();
        hints(g, words() - 4, height - 24, t);
        if (t < 1) g.fill(0, 0, width, height, Ui.fade(0xFF02040A, 1 - t));
    }

    /** The device itself at 0, 0; all in dots of its picture. */
    protected abstract void device(GuiGraphics g, int x, int y, int mx, int my, float partial);

    /** A line of the list that can be clicked. */
    private record Row(List<FormattedCharSequence> words, boolean on, boolean lit, int number, Runnable does) {
        int high() {
            return words.size() * 10 + 9;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private int rowsTop;

    private int row(double x, double my) {
        double mx = (x - words()) / dot();
        my /= dot();
        int y = rowsTop;
        for (int i = 0; i < rows.size(); i++) {
            int h = rows.get(i).high();
            if (my >= y && my < y + h && mx >= -8 && mx < room()) return i;
            y += h;
        }
        return -1;
    }

    private List<FormattedCharSequence> split(String s, int room) {
        List<FormattedCharSequence> all = font.split(Component.literal(s), room);
        return all.subList(0, Math.min(3, all.size()));
    }

    /** What is heard; a radio lets only a part of it through. */
    protected String through(String s) {
        return s;
    }

    /** What stands on the panel while nobody talks. */
    protected abstract String idle();

    /** One of those who can be reached was clicked. */
    protected abstract void choose(FarContact c);

    protected abstract boolean chosen(FarContact c);

    /** @return null: this one is not in the list */
    protected abstract String label(FarContact c);

    /** Where the words begin; it has to be dark behind them. */
    protected int said = 1000;

    /** Words stand in the dark, without a window around them. */
    private void say(GuiGraphics g, float alpha, int mx, int my, float partial) {
        rows.clear();
        List<FormattedCharSequence> text;
        boolean talks = talks();
        if (talks) {
            String whole = choice != null && choice.promptKey().isPresent()
                    ? client.locale().text(choice.promptKey().get())
                    : fullText;
            int shown = choice != null ? whole.length() : Math.min(whole.length(), visibleChars(partial));
            text = font.split(Component.literal(through(whole.substring(0, shown))), room());
            if (choice != null)
                for (int i = 0; i < choice.options().size(); i++) {
                    DialoguePayloads.Option o = choice.options().get(i);
                    int n = i;
                    rows.add(new Row(split(label(o), room() - 24), o.enabled(), false, i + 1, () -> pick(n)));
                }
        } else {
            text = font.split(Component.literal(idle()), room());
            for (FarContact c : call != null ? List.<FarContact>of() : people())
                if (label(c) != null)
                    rows.add(new Row(split(label(c), room() - 12), true, chosen(c), 0, () -> choose(c)));
        }
        int more = 0;
        for (Row r : rows) more += r.high();
        int lines = Math.max(talks && choice == null ? 3 : 1, text.size());
        int all = more + lines * LINE + (timed() ? 8 : 0) + (more > 0 ? 6 : 0), low = Math.round(height / dot());
        int x = 0, y = centred() ? (low - all) / 2 : Math.round((height - 36) / dot()) - all;
        said = Math.round((y - 18) * dot());
        String name = talks && line != null
                ? line.speakerKey().map(k -> client.locale().text(k)).orElse("")
                : "";
        if (!name.isEmpty()) {
            int c = Ui.mix(Ui.solid(line.speakerColor()), 0xFFFFFFFF, 0.35f);
            Game.words(g, font, name, x, y - 17, Ui.text(c, alpha));
            g.fillGradient(x, y - 6, x + Ui.ink(font, name), y - 5, Ui.fade(c, 0.7f * alpha), Ui.fade(c, 0.7f * alpha));
        }
        for (FormattedCharSequence s : text) {
            Game.words(g, font, s, x, y, Ui.text(Ui.mix(accent(), 0xFFFFFFFF, talks ? 0.86f : 0.5f), alpha));
            y += LINE;
        }
        y += Math.max(0, lines - text.size()) * LINE + (more > 0 ? 6 : 0);
        rowsTop = y;
        int over = row(mx, my);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            row(g, r, x, y, i == over && r.on || r.lit, alpha);
            y += r.high();
        }
        if (timed()) {
            float part = Mth.clamp(timeoutLeft / (float) choice.timeoutTicks(), 0f, 1f);
            int c = part < 0.3f ? Game.red() : Game.gold();
            g.fill(x, y + 5, x + Math.round(room() * part), y + 7, Ui.fade(c, alpha));
        }
        if (line != null && choice == null && complete && !sent && ready()) {
            int bob = Math.round(Mth.sin(net.minecraft.Util.getMillis() / 220f));
            Sign.NEXT.draw(g, x + room() - Sign.SIZE - 4, rowsTop - Sign.SIZE + 2 + bob, 1);
        }
    }

    private void row(GuiGraphics g, Row r, int x, int y, boolean lit, float alpha) {
        int glow = accent(), end = x + room();
        if (lit) {
            int steps = 24;
            for (int i = 0; i < steps; i++)
                g.fill(
                        x - 8 + (end - x + 8) * i / steps,
                        y,
                        x - 8 + (end - x + 8) * (i + 1) / steps,
                        y + r.high() - 1,
                        Ui.fade(glow, alpha * 0.42f * (1 - i / (float) steps)));
            g.fill(x - 8, y, x - 6, y + r.high() - 1, Ui.fade(glow, alpha));
        }
        int color = !r.on ? Game.off() : lit ? 0xFFFFFFFF : Ui.mix(accent(), 0xFFFFFFFF, 0.7f), in = x, at = y + 5;
        if (r.number > 0) {
            Game.words(
                    g,
                    font,
                    String.valueOf(r.number),
                    in,
                    at,
                    Ui.text(!r.on ? Game.off() : lit ? 0xFFFFFFFF : glow, alpha));
            in += 13;
        }
        for (FormattedCharSequence s : r.words) {
            Game.words(g, font, s, in, at, Ui.text(color, alpha));
            at += 10;
        }
    }

    /** The colour of its light. */
    protected abstract int accent();

    private boolean timed() {
        return choice != null && choice.timeoutTicks() > 0;
    }

    /** Below the panel: what the keys do now. */
    private void hints(GuiGraphics g, int x, int y, float alpha) {
        List<String> all = new ArrayList<>();
        if (line != null && choice == null) {
            all.add(dev.mce.client.ui.Keys.label(minecraft.options.keyJump));
            all.add(I18n.get("mce.play.far.next"));
        }
        if (!talks()) all.addAll(keys());
        if (!talks() || skippable()) {
            all.add("Esc");
            all.add(I18n.get("mce.play.far.close"));
        }
        x += 4;
        for (int i = 0; i < all.size(); i += 2) {
            x += Game.chip(g, font, all.get(i), x, y, alpha) + (all.get(i + 1).isEmpty() ? 2 : 5);
            if (all.get(i + 1).isEmpty()) continue;
            g.drawString(font, all.get(i + 1), x, y, Ui.text(Game.bright(), alpha * 0.8f));
            x += font.width(all.get(i + 1)) + 12;
        }
    }

    /** Pairs of a key and what it does. */
    protected List<String> keys() {
        return List.of();
    }

    /** Whether the talk may go on. */
    protected boolean ready() {
        return true;
    }

    @Override
    protected void primary() {
        if (ready() || !complete) super.primary();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        int i = beside() ? row(mx, my) : -1;
        if (i >= 0 && rows.get(i).on) {
            MceSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.25f);
            rows.get(i).does.run();
        } else if (!handled(mx, my) && line != null && choice == null) primary();
        return true;
    }

    /** The click was for the device. */
    protected abstract boolean handled(double mx, double my);
}
