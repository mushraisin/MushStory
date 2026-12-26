package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** By the fire the player turns to somebody with the mouse, or with the arrows (D104). */
final class CampScreen extends Screen implements Aside {
    /** A key that was meant for the talk before must not put the player to sleep. */
    private static final int CALM = 30;

    /** Something at the bottom that is done with a key or a click. */
    private record Deed(String key, String words, Runnable does) {}

    private final CampView view;
    private final List<Deed> deeds = new ArrayList<>();
    private int age, over = -1;
    private int[] ends = {};
    private boolean keys;

    CampScreen(CampView view) {
        super(Component.translatable("mce.play.camp"));
        this.view = view;
    }

    @Override
    protected void init() {
        deeds.clear();
        if (view.time.day)
            deeds.add(new Deed(
                    Keys.label(minecraft.options.keyJump),
                    I18n.get("mce.play.camp.wait", clock(view.time.hour)),
                    () -> view.ask("wait", 1)));
        else if (view.sleep)
            deeds.add(new Deed(
                    Keys.label(minecraft.options.keyJump),
                    I18n.get("mce.play.camp.sleep", clock(view.time.until)),
                    () -> view.ask("sleep", 1)));
        if (view.hurt()) deeds.add(new Deed(Keys.label(view.care), I18n.get("mce.play.camp.treat"), view::treat));
        if (view.skills.get() != null) deeds.add(new Deed("R", I18n.get("mce.play.skills"), view.skills.get()));
        deeds.add(new Deed("Esc", I18n.get("mce.play.camp.up"), () -> view.ask("up", 1)));
    }

    private static String clock(double hour) {
        int minutes = (int) Math.round(hour * 60);
        return String.format(java.util.Locale.ROOT, "%d:%02d", minutes / 60 % 24, minutes % 60);
    }

    // --- the mouse and the keys ---

    private int find(double x, double y) {
        int best = -1;
        double near = 46;
        for (int i = 0; i < view.guests.size(); i++) {
            var spots = view.tools.screen();
            var b = spots.of(width, height, view.body(i));
            var s = spots.of(width, height, view.guests.get(i).sign.middle);
            if (b.behind()) continue;
            double mx = x - width / 2.0, my = y - height / 2.0;
            double t = Mth.clamp((my - s.y()) / Math.max(1, b.y() - s.y()), 0, 1);
            double d = Math.hypot(mx - Mth.lerp(t, s.x(), b.x()), my - Mth.lerp(t, s.y(), b.y()));
            if (d >= near) continue;
            near = d;
            best = i;
        }
        return best;
    }

    @Override
    public void mouseMoved(double x, double y) {
        keys = false;
        over = deed(x, y);
        look(over >= 0 ? -1 : find(x, y));
    }

    private void look(int i) {
        if (i == view.near) return;
        view.near = i;
        if (i >= 0) MceSounds.play(SoundEvents.AMETHYST_BLOCK_STEP, 1.1f + i * 0.08f, 0.35f);
    }

    private int deed(double x, double y) {
        if (y < height - 32 || y > height - 8) return -1;
        for (int i = 0; i + 1 < ends.length; i++) if (x >= ends[i] && x < ends[i + 1]) return i;
        return -1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mouseMoved(x, y);
        if (button != 0 || age < 6) return true;
        if (over >= 0) act(deeds.get(over));
        else talk();
        return true;
    }

    private void act(Deed d) {
        MceSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.25f);
        d.does.run();
    }

    private void talk() {
        int i = view.near;
        if (i < 0 || !view.guests.get(i).talk) return;
        MceSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.25f);
        view.ask("talk", i);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        int n = view.guests.size();
        for (Deed d : deeds) {
            boolean mine = d.key.equals("Esc") || d.key.equals("R")
                    ? key == (d.key.equals("R") ? GLFW.GLFW_KEY_R : GLFW.GLFW_KEY_ESCAPE)
                    : d.words.equals(I18n.get("mce.play.camp.treat"))
                            ? view.care.matches(key, scan)
                            : minecraft.options.keyJump.matches(key, scan);
            if (!mine) continue;
            if (key == GLFW.GLFW_KEY_ESCAPE || age >= CALM) act(d);
            return true;
        }
        int step = key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_LEFT
                ? -1
                : key == GLFW.GLFW_KEY_D || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_TAB ? 1 : 0;
        if (step != 0 && n > 0) {
            keys = true;
            look(view.near < 0 ? (step > 0 ? 0 : n - 1) : Math.floorMod(view.near + step, n));
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_E) talk();
        return true;
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void removed() {
        view.near = -1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    // --- the picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float alpha = Math.min(1, (age + partial) / 14f);
        for (int i = 0; i < view.guests.size(); i++) name(g, i, alpha);
        bottom(g, alpha);
    }

    private void name(GuiGraphics g, int i, float alpha) {
        var who = view.guests.get(i);
        float a = alpha * who.sign.near;
        boolean fresh = who.talk && !who.talked;
        var at = view.tools.screen().of(width, height, view.name(i));
        int cx = Math.round(width / 2f + at.x()), y = Math.round(height / 2f + at.y());
        if (fresh && a < 0.9f) ember(g, cx, y - 4, alpha * (1 - who.sign.near));
        if (a < 0.03f) return;
        int half = Math.max(Ui.ink(font, who.called), Ui.ink(font, who.step)) / 2 + 15;
        int top = y - 36;
        Game.slip(g, cx - half, top, cx + half, top + 29, a);
        Game.centered(g, font, who.called, cx, top + 5, Ui.text(Game.bright(), a));
        Game.centered(g, font, who.step, cx, top + 15, Ui.text(Game.muted(), a));
        if (!who.talk) return;
        String talk = I18n.get("mce.play.camp.talk");
        int w = Ui.ink(font, talk) + 16;
        Sign.MOUSE_LEFT.at(g, cx - w / 2 + 5, top + 39, a);
        Game.words(g, font, talk, cx - w / 2 + 16, top + 35, Ui.text(who.talked ? Game.muted() : Game.text(), a));
    }

    /** Somebody has something to say: a spark over them, in dots of the game. */
    private void ember(GuiGraphics g, int cx, int y, float a) {
        double t = net.minecraft.Util.getMillis() / 1000.0;
        int up = (int) Math.round(Math.sin(t * 2.2) * 1.5);
        int glow = Ui.fade(0xFFFF8A2E, a * 0.22f), out = Ui.fade(0xFFFFA24A, a), in = Ui.fade(0xFFFFF0CC, a);
        y += up;
        g.fill(cx - 3, y - 2, cx + 4, y + 3, glow);
        g.fill(cx - 2, y - 3, cx + 3, y + 4, glow);
        g.fill(cx - 1, y, cx + 2, y + 1, out);
        g.fill(cx, y - 1, cx + 1, y + 2, out);
        g.fill(cx, y, cx + 1, y + 1, in);
    }

    private void bottom(GuiGraphics g, float alpha) {
        int w = 0;
        for (Deed d : deeds) w += Ui.capWidth(font, d.key) + 6 + Ui.ink(font, d.words) + 18;
        int x = width / 2 - w / 2, y = height - 22;
        Game.slip(g, x - 4, y - 8, x + w - 4, y + 15, alpha);
        ends = new int[deeds.size() + 1];
        x += 5;
        for (int i = 0; i < deeds.size(); i++) {
            Deed d = deeds.get(i);
            ends[i] = x - 9;
            x += Game.chip(g, font, d.key, x, y, alpha) + 6;
            Game.words(g, font, d.words, x, y, Ui.text(i == over ? Game.bright() : Game.text(), alpha));
            x += Ui.ink(font, d.words) + 18;
        }
        ends[deeds.size()] = x - 9;
    }
}
