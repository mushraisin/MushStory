package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The two lines of buttons in the editor of scenes (D184): over the picture, and between it and the scale. */
final class CutBar {
    static final int TOP = 18;
    private static final int TALL = 14, GAP = 2;

    private final TimelineScreen s;
    private final Font font = Minecraft.getInstance().font;
    private final List<UiButton> over = new ArrayList<>(), under = new ArrayList<>();
    private UiButton play, film, free, stick, whole, undo;
    private int nameX, nameTill, clockX, clockTill;

    CutBar(TimelineScreen s) {
        this.s = s;
    }

    private UiButton make(List<UiButton> to, String name, Icon icon, int x, int w, Runnable does) {
        UiButton b = new UiButton(Component.translatable("mce.editor." + name), x, 2, w, TALL, does).icon(icon);
        to.add(b);
        s.button(b);
        return b;
    }

    private int wide(String name) {
        return font.width(Component.translatable("mce.editor." + name)) + Icon.SIZE + 11;
    }

    void init(int width) {
        over.clear();
        under.clear();
        int x = 3;
        make(over, "time.back", Icon.BACK, x, 18, s::onClose);
        make(over, "side.list", Icon.CHOICE, x + 20, 18, s.session.side::toggle);
        nameX = x + 44;
        int right = width - Help.room(font, s) - Veil.room(font, true) - 20;
        int save = wide("time.save"), test = wide("time.test");
        make(over, "time.save", Icon.SAVE, right -= save + GAP, save, s::save).primary();
        make(over, "time.test", Icon.START, right -= test + GAP, test, s::test);
        int next = wide("next");
        make(over, "next", Icon.REACH, right -= next + GAP, next, s::next).primary();
        make(over, "cut.redo", Icon.REDO, right -= 18 + 6, 18, () -> s.keys.undo(true));
        undo = make(over, "cut.undo", Icon.UNDO, right -= 18 + GAP, 18, () -> s.keys.undo(false));
        int a = wide("cut.film"), b = wide("cut.free"), room = right - 10 - nameX - 60;
        if (a + b > room) a = b = 20;
        free = make(over, "cut.free", Icon.WORLD, right -= b + 8, b, () -> s.look(true));
        film = make(over, "cut.film", Icon.CAMERA, right -= a + GAP, a, () -> s.look(false));
        make(over, "time.look_around", Icon.WALK, right -= 18 + 6, 18, () -> s.session.lookAround(s));
        nameTill = right - 4;

        x = 3;
        for (Object[] o : new Object[][] {
            {"cut.add", Icon.PLUS, (Runnable) () -> s.offer(TimelineScreen.NONE, "tracks")},
            {"cut.shot", Icon.CAMERA, (Runnable) () -> s.keys.shot(s.time)},
            {"time.step", Icon.TALK, (Runnable) s::step}
        }) {
            int w = wide((String) o[0]);
            make(under, (String) o[0], (Icon) o[1], x, w, (Runnable) o[2]);
            x += w + GAP;
        }
        x += 4;
        make(under, "cut.key", Icon.MARK, x, 18, s.keys::here);
        make(under, "cut.copy", Icon.COPY, x + 20, 18, s.keys::copy);
        make(under, "cut.delete", Icon.TRASH, x + 40, 18, s.keys::delete);
        x += 62;
        int end = width - 3;
        whole = make(under, "cut.whole", Icon.FIT, end -= 18, 18, s.view.scale::whole);
        stick = make(under, "cut.magnet", Icon.MAGNET, end -= 18 + GAP, 18, () -> s.view.scale.sticks = !s.view.scale.sticks);
        int middle = Math.max(x + 116, width / 2 + 20);
        make(under, "cut.first", Icon.FIRST, middle - 32, 18, () -> s.seek(0));
        play = make(under, "time.play", Icon.PLAY, middle - 12, 30, s::togglePlay);
        make(under, "cut.last", Icon.LAST, middle + 20, 18, () -> s.seek(SceneKeys.duration(s.tree.doc)));
        clockX = x;
        clockTill = middle - 36;
    }

    /** Before the buttons are drawn. {@code y}: where the line under the picture is. */
    void show(boolean seen, boolean below, int y) {
        over.forEach(b -> b.visible = seen);
        under.forEach(b -> {
            b.visible = seen && below;
            b.setY(y + 2);
        });
        if (play == null) return;
        play.icon(s.running ? Icon.PAUSE : Icon.PLAY);
        play.setMessage(Component.translatable(s.running ? "mce.editor.time.pause" : "mce.editor.time.play"));
        boolean own = s.eye().free();
        film.picked(!own);
        free.picked(own);
        stick.picked(s.view.scale.sticks);
        whole.picked(s.view.scale.isWhole());
    }

    void back(GuiGraphics g, int width, boolean below, int y) {
        g.fillGradient(0, 0, width, TOP, 0xFF1C2132, 0xFF141825);
        g.fill(0, TOP - 1, width, TOP, 0xFF0B0D14);
        String name = s.tree.name() + (s.tree.dirty ? " *" : "");
        g.drawString(font, Ui.fit(font, name, nameTill - nameX), nameX, 5, s.tree.dirty ? Ui.gold() : Ui.text(), false);
        if (!below) return;
        g.fillGradient(0, y, width, y + CutView.TOOLS, 0xFF1C2132, 0xFF141825);
        g.fill(0, y, width, y + 1, Ui.line());
        g.fill(width / 2 - 8, y - 1, width / 2 + 8, y + 1, Ui.muted()); // it can be pulled
        String now = String.format(Locale.ROOT, "%.1f", s.time / 20.0);
        String all = String.format(Locale.ROOT, " / %.1f", SceneKeys.duration(s.tree.doc) / 20.0);
        int w = font.width(now + all), x = clockTill - w - 4;
        if (x < clockX) return;
        g.drawString(font, now, x, y + 6, Ui.gold(), false);
        g.drawString(font, all, x + font.width(now), y + 6, Ui.muted(), false);
    }
}
