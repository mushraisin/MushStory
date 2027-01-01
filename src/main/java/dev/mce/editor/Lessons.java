package dev.mce.editor;

import dev.mce.client.selftest.Told;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The lesson that is going on: a card says what to do now, and the button for it shines. */
final class Lessons {
    private static final int W = 236, PAD = 9;

    private final Side side;
    private Lesson lesson;
    private int step;
    private int x, y, h, nextX, w = W;
    private boolean next;

    Lessons(Side side) {
        this.side = side;
    }

    void start(Lesson l) {
        lesson = l;
        step = 0;
    }

    private Lesson.Step now() {
        return lesson.steps().get(step);
    }

    private void go() {
        step++;
        if (step < lesson.steps().size()) return;
        lesson = null;
        Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("mce.editor.lesson.done"));
    }

    /** Every tick: is what the step asks for there? */
    void tick(Screen s) {
        if (lesson == null || now().done() == null) return;
        if (now().done().test(s)) go();
    }

    private static boolean ours(Screen s) {
        return s instanceof HomeScreen
                || s instanceof TimelineScreen
                || s instanceof StoryScreen
                || s instanceof WhenScreen
                || s instanceof GraphScreen
                || s instanceof TalkScreen;
    }

    /** What to press now: a button, a card or a line beside the map; null when there is nothing to show. */
    private ScreenRectangle button(Screen s) {
        String want = now().button();
        if (s instanceof StoryScreen m) {
            if (m.naming()) want = "mce.editor.home.make";
            else if (want.startsWith("+")) {
                int at = m.panel.where(want.substring(1));
                int left = m.width - StoryScreen.SIDE + 3;
                return at < 0 ? null : new ScreenRectangle(left, at, StoryScreen.SIDE - 16, StoryPanel.LINE - 1);
            }
        }
        if (want.equals("@map")) return s instanceof Side.On ? side.map(s) : null;
        if (want.startsWith("*"))
            return s instanceof TimelineScreen t ? t.picture.where(I18n.get("mce.editor." + want.substring(1))) : null;
        String words = want.startsWith("?") ? DocWords.large(EditorText.value("when", want.substring(1))) : null;
        for (var c : s.children())
            if (c instanceof AbstractWidget w
                    && w.visible
                    && (words != null
                            ? w.getMessage().getString().equals(words)
                            : w.getMessage().getContents() instanceof TranslatableContents t
                                    && t.getKey().equals(want))) return w.getRectangle();
        return want.isEmpty() || !(s instanceof Told t) ? null : t.told(I18n.get(want)).orElse(null);
    }

    void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        if (lesson == null || !ours(e.getScreen())) return;
        double mx = e.getMouseX(), my = e.getMouseY();
        if (mx < x || mx >= x + w || my < y || my >= y + h) return;
        e.setCanceled(true);
        if (my < y + 18 && mx >= x + w - 18) lesson = null;
        else if (next && my >= y + h - 20 && mx >= nextX) go();
    }

    void render(ScreenEvent.Render.Post e) {
        Screen s = e.getScreen();
        if (lesson == null || !ours(s) || s instanceof Veil.Of v && !v.veil().open()) return;
        GuiGraphics g = e.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        ScreenRectangle b = s instanceof TimelineScreen t && t.busy() ? null : button(s);
        w = s instanceof TimelineScreen ? KeyPanel.WIDTH + 20 : W;
        var rows = font.split(
                Component.translatable("mce.editor.lesson." + lesson.name() + "." + now().words()), w - 2 * PAD);
        next = now().done() == null;
        h = 24 + rows.size() * 10 + (next ? 20 : 6);
        place(s, b);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // over the list of "Add" too
        if (b != null) {
            float shine = 0.55f + 0.45f * (float) Math.sin(Util.getMillis() / 220.0);
            for (int i = 1; i <= 2; i++)
                Ui.frame(g, b.left() - i, b.top() - i, b.right() + i, b.bottom() + i, Ui.fade(Ui.gold(), shine / i));
        }
        Ui.panel(g, x, y, x + w, y + h);
        Ui.panel(g, x, y, x + w, y + h); // twice: no text may show through
        String head =
                I18n.get("mce.editor.lesson.step", step + 1, lesson.steps().size());
        g.drawString(font, head, x + PAD, y + 7, Ui.gold());
        Icon.CROSS.draw(g, x + w - 15, y + 6, Ui.soft());
        for (int i = 0; i < rows.size(); i++) g.drawString(font, rows.get(i), x + PAD, y + 21 + i * 10, Ui.text());
        if (next) {
            String go = I18n.get("mce.editor.lesson.next");
            nextX = x + w - PAD - font.width(go) - 14;
            g.drawString(font, go, nextX + 2, y + h - 14, Ui.gold());
            Icon.CLOSED.draw(g, x + w - PAD - 10, y + h - 15, Ui.gold());
        }
        g.pose().popPose();
    }

    /** Beside the button, or in the corner of the picture where it hides nothing that is needed. */
    private void place(Screen s, ScreenRectangle b) {
        x = 8;
        y = 24;
        if ((s instanceof GraphScreen || s instanceof TalkScreen || s instanceof StoryScreen) && b == null)
            y = s.height - h - 50; // the talk begins at the top
        if (s instanceof TimelineScreen) { // over the sky: no list and no card is there
            x = 4;
            y = CutBar.TOP + 4;
            return;
        }
        if (b == null) return;
        if (now().button().equals("@map")) { // the list at the left stays in sight
            x = b.right() + 8;
            y = b.top();
            return;
        }
        if (s instanceof StoryScreen m
                && !m.naming()
                && b.left() > s.width - StoryScreen.SIDE) { // the list stays in sight
            x = b.left() - w - 12;
            y = s.height - h - 34;
            return;
        }
        if (s instanceof TalkScreen && b.left() > s.width / 2 && b.top() > 40) { // the cards at the right stay in sight
            x = s.width * 2 / 3 - w - 12;
            y = s.height - h - 34;
            return;
        }
        x = Math.clamp(b.left(), 4, s.width - w - 4);
        y = b.bottom() + 6;
        if (y + h > s.height - 4) y = b.top() - h - 6;
        if (s instanceof TalkScreen) y = Math.min(y, s.height - 48 - h); // the buttons for a word stay in sight
    }
}
