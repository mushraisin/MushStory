package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.WoundsEvent;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Wounds;
import dev.mce.data.model.Wounds.Cure;
import dev.mce.data.model.Wounds.Kind;
import dev.mce.data.model.Wounds.Part;
import dev.mce.data.model.Wounds.Way;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** The player treats their wounds (D96, D98); the place itself is {@link CareStage}. */
final class CareScreen extends Screen implements Aside {
    private static final int PARTS = Part.EACH.size();

    private final WoundsView view;
    private final CareStage stage;
    private final CareBelt belt;
    private final List<Cure> known;
    private CareHand hand;
    private int age, over = -1, at = -1, after, refused;
    private double mx, my;
    private boolean down, sent, leaves;

    CareScreen(WoundsView view, CareStage stage, List<Cure> known, Cure first, boolean free) {
        super(Component.translatable("mce.play.wounds"));
        this.view = view;
        this.stage = stage;
        this.known = known;
        belt = new CareBelt(known, free, this::helps);
        belt.choose(first);
        belt.look();
        stage.open();
    }

    // --- what can be done ---

    private WoundsEvent.Spot spot(int i) {
        var s = view.mine();
        return s == null ? null : s.parts()[i];
    }

    private boolean fits(int i, Cure c) {
        var s = spot(i);
        if (s == null || !s.open() || c == null || !c.fits(Part.EACH.get(i), Kind.values()[s.kind()])) return false;
        return c.power() > 0 || !s.clean(); // it is washed once
    }

    private boolean helps(Cure c) {
        if (c.taken()) return true;
        for (int i = 0; i < PARTS; i++) if (fits(i, c)) return true;
        return false;
    }

    private int find() {
        Cure c = belt.chosen();
        if (c != null && c.taken()) return far(stage.box(0)) < 14 ? CareStage.MOUTH : -1;
        int best = -1;
        double near = 10;
        for (int i = 0; i < PARTS; i++) {
            double d = open(i) ? far(stage.box(i)) : near;
            if (d >= near) continue;
            near = d;
            best = i;
        }
        return best;
    }

    private boolean open(int i) {
        var s = spot(i);
        return s != null && s.open();
    }

    private double far(float[] b) {
        return Math.hypot(Math.max(0, Math.max(b[0] - mx, mx - b[2])), Math.max(0, Math.max(b[1] - my, my - b[3])));
    }

    // --- the mouse and the keys ---

    @Override
    public void mouseMoved(double x, double y) {
        mx = x;
        my = y;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mouseMoved(x, y);
        if (button == 1 && !sent) stop();
        if (button != 0 || sent || leaves || stage.seen() < 0.5f) return true;
        var slot = belt.over(width, height, x, y);
        if (slot != null) {
            stop();
            belt.choose(slot.cure());
            MceSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.25f);
            return true;
        }
        down = true;
        if (at >= 0) hand.press(x, y); // it goes on where it was, near to the wound already
        else {
            int i = find();
            if (i < 0) return true;
            if (i != CareStage.MOUTH && !fits(i, belt.chosen())) {
                MceSounds.play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f, 0.4f);
                refused = 40;
                return true;
            }
            at = i;
            hand = new CareHand(belt.chosen(), view.quick());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) down = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double wide, double by) {
        if (sent) return true;
        stop();
        belt.step(by > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && at >= 0 && !sent) { // first a step back from the wound
            stop();
            return true;
        }
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 && !sent) {
            stop();
            belt.key(key - GLFW.GLFW_KEY_1);
            return true;
        }
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void stop() {
        at = -1;
        hand = null;
        view.doing(-1, 0, 0);
    }

    @Override
    public void onClose() {
        leaves = true;
        stage.leave();
    }

    @Override
    public void removed() {
        view.doing(-1, 0, 0);
        stage.leave();
    }

    // --- time ---

    @Override
    public void tick() {
        age++;
        if (refused > 0) refused--;
        var p = minecraft.player;
        if (p == null || p.isDeadOrDying()) {
            super.onClose();
            return;
        }
        if (p.hurtTime > 0 && p.hurtTime == p.hurtDuration - 1 && age > 5) onClose(); // no time for this now
        if (leaves) {
            if (!stage.on()) super.onClose();
            return;
        }
        belt.look();
        if (sent) {
            if (++after > 12) {
                sent = false;
                after = 0;
                stop();
            }
        } else if (at >= 0) treat();
        boolean ill = false;
        for (int i = 0; i < PARTS; i++) ill |= open(i);
        if (!sent && at < 0 && age > 20 && !ill && ++after > 30) onClose();
        int shown = at >= 0 ? at : over;
        stage.at(shown == CareStage.MOUTH ? 0 : shown, at);
    }

    private void treat() {
        Cure c = belt.chosen();
        if (c == null || at != CareStage.MOUTH && !fits(at, c)) {
            stop();
            return;
        }
        hand.tick(mx, my, down);
        if (at != CareStage.MOUTH && c.cloth() != Wounds.Cloth.NONE && hand.done(1) > 0.05f)
            view.doing(at, c.cloth().ordinal(), Mth.clamp((int) Math.ceil(hand.done(1) * 4), 1, 4));
        if (!hand.over()) return;
        sent = true;
        after = 0;
        JsonObject o = new JsonObject();
        o.addProperty("item", c.item().toString());
        if (at != CareStage.MOUTH) o.addProperty("part", at);
        PlayView.send("wounds", o);
        if (c.taken()) MceSounds.play(SoundEvents.PLAYER_BURP, 1.3f, 0.2f);
        else MceSounds.play(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 1);
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.7f);
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float partial) {}

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        stage.veil(g);
        float a = leaves ? 0 : stage.seen();
        if (a < 0.05f) return;
        over = at >= 0 ? at : find();
        for (int i = 0; i < PARTS; i++) if (open(i) && at < 0) mark(g, i, partial, a);
        if (at >= 0) {
            hand.place(stage.box(at));
            if (!sent) hand.draw(g, partial, a);
        }
        if (over >= 0 && over != CareStage.MOUTH) label(g, over, a);
        float far = a * Math.max(0, 1 - stage.near() * 2); // words do not lie on the body when it is near
        if (far > 0.05f)
            Game.heading(
                    g,
                    font,
                    title.getString(),
                    width / 2,
                    14,
                    Math.min(150, width / 2 - 20),
                    Ui.fade(Game.shine(), far));
        belt.draw(g, font, at >= 0 ? -1 : x, y, a, a < 0.05f ? 0 : far / a);
        hint(g, a);
        if (at >= 0 && !sent && a > 0.5f && !belt.item().isEmpty()) { // it is in the hand
            g.pose().pushPose();
            g.pose().translate(x + 5, y + 3, 260);
            g.pose().scale(1.5f, 1.5f, 1);
            g.renderItem(belt.item(), 0, 0);
            g.pose().popPose();
        }
    }

    /** Four corners around a wound; they breathe until it is looked at. */
    private void mark(GuiGraphics g, int i, float partial, float a) {
        float[] b = stage.box(i);
        boolean lit = i == over, can = fits(i, belt.chosen());
        int off = lit ? 2 : 3 + Math.round(Mth.sin((age + partial) * 0.15f + i) * 1.2f), l = 4;
        int c = Ui.fade(lit && can ? Game.shine() : WoundsView.color(spot(i)), a * (can ? 1 : 0.45f));
        int x0 = Math.round(b[0]) - off,
                y0 = Math.round(b[1]) - off,
                x1 = Math.round(b[2]) + off,
                y1 = Math.round(b[3]) + off;
        for (int[] k : new int[][] {{x0, y0, 1, 1}, {x1, y0, -1, 1}, {x0, y1, 1, -1}, {x1, y1, -1, -1}}) {
            line(g, k[0], k[1], k[0] + k[2] * l, k[1] + k[3], c);
            line(g, k[0], k[1], k[0] + k[2], k[1] + k[3] * l, c);
        }
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1), c);
    }

    /** What it is, how bad, what comes of it, and how long what is on it will hold. */
    private void label(GuiGraphics g, int i, float a) {
        var part = Part.EACH.get(i);
        var s = spot(i);
        String name = I18n.get("mce.wound.part." + part.id),
                kind = I18n.get("mce.wound.kind." + Kind.values()[s.kind()].id);
        String does = I18n.get("mce.wound.does." + part.id.split("_")[0].toLowerCase(Locale.ROOT));
        int holds = view.holds(i) / 20;
        String more = s.held() > 0
                ? I18n.get("mce.wound.holds", holds / 60, String.format(Locale.ROOT, "%02d", holds % 60))
                : s.clean() ? I18n.get("mce.wound.clean") : "";
        int wide = Math.max(
                        font.width(name) + 40, Math.max(Math.max(font.width(does), font.width(kind)), font.width(more)))
                + 20;
        int high = more.isEmpty() ? 43 : 54, icons = high - 2;
        var help = s.level() == 0
                ? List.<Cure>of()
                : known.stream()
                        .filter(c -> !c.taken() && fits(i, c))
                        .limit(Math.max(1, (wide - 20) / 18))
                        .toList();
        if (!help.isEmpty()) high += 19;
        float[] b = stage.box(i);
        boolean left = i == 3 || i == 5 || i < 2; // the moth is on the other side
        int x0 = left
                ? Math.max(6, Math.round(Math.min(b[0], stage.box(2)[0])) - 26 - wide)
                : Math.min(width - wide - 6, Math.round(Math.max(b[2], stage.box(3)[2])) + 26);
        int y0 = Mth.clamp(Math.round((b[1] + b[3]) / 2) - high / 2, 34, height - 104 - high);
        Game.slip(g, x0, y0, x0 + wide, y0 + high, a);
        Game.words(g, font, name, x0 + 10, y0 + 8, Ui.text(Game.gold(), a));
        int bad = s.level() + s.held();
        for (int k = 0; k < Wounds.WORST; k++) {
            int px = x0 + wide - 10 - (Wounds.WORST - k) * 7;
            g.fill(px, y0 + 9, px + 5, y0 + 14, Ui.fade(k < bad ? WoundsView.color(s) : 0xFF1C2740, a));
        }
        Game.words(g, font, kind, x0 + 10, y0 + 19, Ui.text(Game.text(), a));
        Game.words(g, font, does, x0 + 10, y0 + 30, Ui.text(Game.soft(), a));
        if (!more.isEmpty()) Game.words(g, font, more, x0 + 10, y0 + 41, Ui.text(Game.calm(), a));
        for (int k = 0; k < help.size() && a > 0.5f; k++) { // what would help, also when the player has none of it
            var item = new ItemStack(BuiltInRegistries.ITEM.get(help.get(k).item()));
            int ix = x0 + 9 + k * 18, iy = y0 + icons;
            g.renderItem(item, ix, iy);
            if (!belt.has(help.get(k))) g.fill(RenderType.guiOverlay(), ix, iy, ix + 16, iy + 16, 0xA00B1426);
        }
    }

    /** What the hand has to do. */
    private void hint(GuiGraphics g, float a) {
        Cure c = belt.chosen();
        if (c == null) { // the belt says it when it is empty
            if (refused > 0)
                Ui.centered(g, font, I18n.get("mce.wound.need"), width / 2, height - 17, Ui.text(0xFFFF8A78, a));
            else if (!belt.empty())
                Ui.centered(g, font, I18n.get("mce.wound.none"), width / 2, height - 17, Ui.text(Game.calm(), a));
            return;
        }
        Way way = c.way();
        String s = at >= 0
                ? I18n.get("mce.wound.way." + way.id)
                : I18n.get(way == Way.DRINK ? "mce.wound.mouth" : helps(c) ? "mce.wound.choose" : "mce.wound.none");
        Ui.centered(g, font, s, width / 2, height - 17, Ui.text(Game.calm(), a));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
