package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.client.MceSounds;
import dev.mce.client.play.RealmStage.Isle;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.List;
import java.util.function.UnaryOperator;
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
import org.lwjgl.glfw.GLFW;

/** The words of {@link RealmStage}: what a world is called, what is said about it, and the plate to go there (D233). */
final class RealmScreen extends Screen {
    // as in tools/make_realms.py
    private static final int NAME = 400, NAME_H = 30, GO = 220, GO_H = 30, SHUT = 300, SHUT_H = 26, LINK = 20;
    private static final String FOLDER = "textures/gui/realms/";

    private final RealmStage stage;
    private final UnaryOperator<String> text;
    private boolean leaves, said, dragged;
    private int age;
    private Plate go;
    private Arrow back, on;
    /** The folder of the style that is worn. */
    private String style = "";

    RealmScreen(RealmStage stage, String title, UnaryOperator<String> text) {
        super(Component.literal(title));
        this.stage = stage;
        this.text = text;
    }

    /** What a world is called; the way back has the name of its gate or of the world it is in. */
    private String called(Isle x) {
        String own = text.apply(x.word("name"));
        if (!own.isBlank()) return own;
        ResourceLocation world = ResourceLocation.tryParse(x.word("world"));
        if (world == null) return I18n.get("mce.realm.back");
        String key = "mce.world." + world.getPath();
        return I18n.exists(key) ? I18n.get(key) : I18n.get("mce.realm.back");
    }

    private String below(Isle x) {
        if (x.is("here")) return I18n.get("mce.realm.here");
        if (x.is("nowhere")) return I18n.get("mce.realm.nowhere");
        if (x.word("state").equals("open")) return "";
        String own = text.apply(x.word("shut"));
        return own.isBlank() ? I18n.get("mce.realm.locked") : own;
    }

    @Override
    protected void init() {
        String s = MceServices.look().style().id() + "/";
        boolean own = s.length() > 1 && minecraft.getResourceManager().getResource(file(s, "crest")).isPresent();
        style = own ? s : "";
        go = addRenderableWidget(new Plate());
        back = addRenderableWidget(new Arrow(-1));
        on = addRenderableWidget(new Arrow(1));
    }

    private static ResourceLocation file(String style, String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", FOLDER + style + name + ".png");
    }

    private ResourceLocation pic(String name) {
        return file(style, name);
    }

    // --- the hand ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        dragged = false;
        if (super.mouseClicked(mx, my, button)) return true;
        List<Isle> all = stage.list();
        for (int i = 0; i < all.size(); i++) {
            float[] b = stage.box(i);
            if (i == stage.at() || mx < b[0] || mx >= b[2] || my < b[1] || my >= b[3]) continue;
            stage.go(i);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        stage.turn(dx * 0.012);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        stage.go(stage.at() - (int) Math.signum(dy == 0 ? dx : dy));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> stage.go(stage.at() - 1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> stage.go(stage.at() + 1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> go();
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    private void go() {
        Isle x = stage.front();
        if (leaves || x == null || stage.seen() < 0.5f) return;
        if (!x.ready()) {
            MceSounds.play(SoundEvents.CHAIN_HIT, 0.8f, 0.8f);
            return;
        }
        MceSounds.play(SoundEvents.AMBIENT_UNDERWATER_ENTER, 0.7f, 0.5f);
        tell(x.word("id"));
        onClose();
    }

    private void tell(String to) {
        if (said) return;
        said = true;
        JsonObject o = new JsonObject();
        if (!to.isEmpty()) o.addProperty("go", to);
        PlayView.send("realms", o);
    }

    @Override
    public void tick() {
        age++;
        Isle x = stage.front();
        go.active = !leaves && x != null && x.ready();
        if (leaves && !stage.on()) super.onClose();
    }

    @Override
    public void onClose() {
        tell("");
        leaves = true;
        stage.leave();
    }

    @Override
    public void removed() {
        tell("");
        stage.leave();
    }

    // --- the words ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        stage.look(mx / (float) width * 2 - 1, my / (float) height * 2 - 1);
        float a = stage.seen();
        if (a <= 0.02f) return;
        LitPaint p = new LitPaint(stage, 1);
        String head = text.apply(title.getString());
        if (head.isBlank()) head = I18n.get("mce.realm.title");
        head = Ui.fit(font, head, width - 120);
        Game.heading(g, font, head, width / 2, 12, Math.max(90, font.width(head) / 2 + 44), Ui.fade(Game.text(), a));
        List<Isle> all = stage.list();
        for (int i = 0; i < all.size(); i++) if (i != stage.at() && Math.abs(i - stage.at()) < 2) aside(g, all.get(i), i, mx, my, a);
        Isle x = stage.front();
        if (x == null) {
            Game.centered(g, font, I18n.get("mce.realm.none"), width / 2f, height / 2f, Ui.fade(Game.soft(), a));
            go.visible = false;
            return;
        }
        List<FormattedCharSequence> rows = Game.rows(font, text.apply(x.word("about")), Math.min(320, width - 100), 2);
        String name = Ui.fit(font, called(x), width / 2);
        int wide = Math.max(132, font.width(name) + 72);
        for (var row : rows) wide = Math.max(wide, font.width(row) + 64);
        wide += wide % 2;
        int high = NAME_H + 10 * rows.size(), low = height - 62, top = low - high;
        String s = below(x);
        hung(g, p, x, s, low, wide, a);
        p.strip(g, pic("name" + rows.size()), width / 2 - wide / 2, top, wide, high, NAME, 2, a);
        p.sprite(g, pic("crest"), width / 2f - 22, top - 21, 44, 32, 1, a);
        Game.centered(g, font, name, width / 2f, top + 11, Ui.fade(x.dark() ? 0xFFC8CAD6 : 0xFFF4F0E4, a));
        for (int i = 0; i < rows.size(); i++) Game.centered(g, font, rows.get(i), width / 2f, top + 22 + 10 * i, Ui.fade(0xFFB6BCCE, a));
        go.visible = s.isEmpty();
        go.setPosition(width / 2 - go.getWidth() / 2, height - 50);
        back.visible = stage.at() > 0;
        on.visible = stage.at() < all.size() - 1;
        if (all.size() > 1) dots(g, p, all, a);
        super.render(g, mx, my, partial);
    }

    /** What hangs on two chains below the name: why nobody goes there, or the button. */
    private void hung(GuiGraphics g, LitPaint p, Isle x, String s, int low, int most, float a) {
        int w = s.isEmpty() ? go.getWidth() : Math.min(width - 40, font.width(s) + (x.is("here") ? 56 : 74));
        w += w % 2;
        for (int side = -1; side <= 1; side += 2)
            p.sprite(g, pic("link"), width / 2f + side * (Math.min(w, most) / 2f - 20) - 3, low - 5, 6, LINK, 1, a);
        if (s.isEmpty()) return;
        String said = Ui.fit(font, s, w - 50);
        if (x.is("here")) {
            p.strip(g, pic("go0"), width / 2 - w / 2, height - 50, w, GO_H, GO, 2, a);
            Game.centered(g, font, said, width / 2f, height - 39, Ui.fade(Game.gold(), a));
            return;
        }
        p.strip(g, pic("shut"), width / 2 - w / 2, height - 50, w, SHUT_H, SHUT, 2, a);
        int from = width / 2 - (HousePaint.LOCK + font.width(said)) / 2;
        p.sprite(g, pic("pip_lock"), from - 2, height - 45, 13, 13, 0, a);
        Game.centered(g, font, said, from + HousePaint.LOCK + font.width(said) / 2f, height - 41, Ui.fade(0xFFE8C08C, a));
    }

    /** Those beside it: what they are called, brighter under the mouse. */
    private void aside(GuiGraphics g, Isle x, int i, int mx, int my, float a) {
        float[] b = stage.box(i);
        boolean over = mx >= b[0] && mx < b[2] && my >= b[1] && my < b[3];
        String s = Ui.fit(font, called(x), 130);
        float cx = Mth.clamp((b[0] + b[2]) / 2, font.width(s) / 2f + 6, width - font.width(s) / 2f - 6);
        boolean room = b[3] + 6 < height - 100; // else its lock would be behind the word
        Game.centered(g, font, s, cx, room ? b[3] + 6 : Math.max(30, b[1] - 13), Ui.fade(over ? 0xFFFFFFFF : 0xFFB4B2BC, a * (over ? 1 : 0.8f)));
    }

    /** One for each world; a shut one is a small lock. */
    private void dots(GuiGraphics g, LitPaint p, List<Isle> all, float a) {
        float x = width / 2f - (all.size() - 1) * 7 - 6.5f;
        for (int i = 0; i < all.size(); i++) {
            boolean here = i == stage.at();
            String s = here ? "on" : all.get(i).dark() ? "lock" : "off";
            p.sprite(g, pic("pip_" + s), x + i * 14, height - 17, 13, 13, 0, here ? a : a * 0.8f);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private final class Plate extends AbstractButton {
        Plate() {
            super(0, 0, even(Math.max(124, font.width(Component.translatable("mce.realm.go")) + 64)), GO_H, Component.translatable("mce.realm.go"));
        }

        @Override
        public void onPress() {
            go();
        }

        @Override
        public void playDownSound(SoundManager sounds) {}

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            float a = stage.seen();
            boolean lit = active && isHoveredOrFocused();
            String how = leaves ? "go2" : lit ? "go1" : "go0";
            new LitPaint(stage, lit ? 1.7f : 1).strip(g, pic(how), getX(), getY(), width, GO_H, GO, 2, a);
            Game.centered(g, font, getMessage().getVisualOrderText(), getX() + width / 2f, getY() + (leaves ? 12 : 11), Ui.fade(lit ? 0xFFFFFFFF : 0xFFDCE4F4, a));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    private static int even(int w) {
        return w + w % 2;
    }

    /** To the world before this one or behind it. */
    private final class Arrow extends AbstractButton {
        private final int way;

        Arrow(int way) {
            super(way < 0 ? 12 : RealmScreen.this.width - 34, RealmScreen.this.height / 2 - 34, 22, 30, Component.translatable(way < 0 ? "mce.realm.before" : "mce.realm.after"));
            this.way = way;
        }

        @Override
        public void onPress() {
            stage.go(stage.at() + way);
        }

        @Override
        public void playDownSound(SoundManager sounds) {}

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            boolean lit = isHovered();
            LitPaint p = new LitPaint(stage, lit ? 1.7f : 1);
            g.pose().pushPose();
            if (way > 0) { // the same one in a mirror
                g.pose().translate(2f * getX() + width, 0, 0);
                g.pose().scale(-1, 1, 1);
            }
            com.mojang.blaze3d.systems.RenderSystem.disableCull();
            p.sprite(g, pic(lit ? "arrow1" : "arrow0"), getX() - (lit ? 1 : 0), getY(), width, height, 1, stage.seen() * (lit ? 1 : 0.8f));
            com.mojang.blaze3d.systems.RenderSystem.enableCull();
            g.pose().popPose();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
