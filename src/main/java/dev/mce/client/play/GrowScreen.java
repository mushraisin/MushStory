package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Covers;
import dev.mce.client.ui.Keys;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** The player puts memories into their skills like coloured glass into a dark window (D109, D141). */
final class GrowScreen extends Screen implements Aside, Covers {
    private static final int WIDE = GrowPhoto.WIDE, TALL = GrowPhoto.TALL;

    private final GrowLook all;
    private final GrowPlace place;
    private final GrowPlace.Hand hand = new GrowPlace.Hand();
    private boolean filled;
    /** The words beside it are larger where there is room. */
    private float words = 1;

    /** Where the memory in the hand was taken. */
    private double takenX, takenY;

    private float heldX, heldY;
    private int piece = -1;
    private long last;
    private float age, no;

    /** Instead of what the skills give: what the player can do for a new memory. */
    private boolean deeds;

    GrowScreen(GrowLook all, GrowPlace place) {
        super(Component.translatable("mce.play.skills"));
        this.all = all;
        this.place = place;
        MceSounds.play("night_in", 1.15f, 0.4f);
    }

    @Override
    protected void init() {
        double real = minecraft.getWindow().getGuiScale();
        words = width < 600 ? 1 : (float) (Math.max(1, Math.floor(real * 1.5 + 0.01)) / real);
        place.fit(width, height);
        place.fill(!filled);
        filled = true;
    }

    void inside(JsonObject in) {
        all.inside(in);
        place.fill(false);
        int n = 0;
        for (int s = 0; s < all.skills(); s++) for (int i = 0; i < all.holds(s); i++) if (all.in(s, i) != null) n++;
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f + 0.06f * n, 1);
    }

    // --- the picture ---

    @Override
    public boolean covers() {
        return place.covers();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0.02f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        age += dt;
        no = Math.max(0, no - dt * 3);
        all.memories.forEach(GrowLook.Memory::look);
        over(mx, my);
        hand.x = mx;
        hand.y = my;
        float alpha = place.draw(g, hand, dt, age);
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        card(g, mx, my, alpha);
        if (hand.held != null) {
            heldX += (mx - heldX) * (1 - (float) Math.exp(-dt * 22));
            heldY += (my - heldY) * (1 - (float) Math.exp(-dt * 22));
            g.pose().translate(0, 0, 100);
            float beside = (float) Math.sin(no * 30) * no * 5;
            if (place.holds()) place.held(g, hand.held, heldX + beside, heldY, alpha);
            else GrowPhoto.draw(
                    g,
                    all,
                    hand.held,
                    Math.round(heldX - WIDE / 2f + beside),
                    Math.round(heldY - TALL / 2f),
                    true,
                    alpha);
        }
        g.pose().popPose();
    }

    /** What the memory under the mouse is about. */
    private String about(GrowLook.Memory m) {
        if (m == null) return "";
        if (m.minutes == 0) return all.text(m.text);
        boolean soon = m.minutes < 100;
        return all.text(m.text) + " - "
                + I18n.get(
                        soon ? "mce.play.skills.left" : "mce.play.skills.hours",
                        soon ? m.minutes : Math.round(m.minutes / 60f));
    }

    private void card(GuiGraphics g, int mx, int my, float alpha) {
        int skill = hand.skill, x = place.cardX(), y = place.cardY() - (all.doing.isEmpty() ? 0 : 11);
        GrowLook.Memory in = skill < 0 || piece < 0 ? null : all.in(skill, piece),
                lies = hand.held == null ? place.at(mx, my) : null,
                over = lies != null ? lies : in;
        int room = (int) ((width - x - 12) / words);
        if (deeds && skill < 0 && over == null && hand.held == null)
            GrowCard.deeds(g, all, x, y, (int) (room * words), 1, alpha);
        else {
            String kind = hand.held != null ? hand.held.kind : lies != null ? lies.kind : null;
            GrowCard.draw(g, all, skill, kind, about(over), x, y, room, words, alpha);
        }
        if (all.doing.isEmpty()) return;
        var does = new Keys.Does(
                minecraft.options.keyPlayerList, I18n.get(deeds ? "mce.play.skills" : "mce.play.skills.deeds"));
        Keys.row(g, font, width - 64, place.cardY() * 2 - 18, alpha, List.of(does));
    }

    // --- the hand ---

    private void over(double mx, double my) {
        int was = hand.skill, c = place.cell(mx, my);
        hand.skill = place.skill(mx, my);
        piece = c >= 0 && c < Glass.MIDDLE ? c % 3 : -1;
        if (hand.skill >= 0 && hand.skill != was)
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_STEP, 1.2f + hand.skill * 0.07f, 0.3f);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        over(mx, my);
        GrowLook.Memory in = hand.skill < 0 || piece < 0 || all.keep ? null : all.in(hand.skill, piece);
        if (button == 1) {
            hand.held = null;
            if (in != null) take(in);
            return true;
        }
        if (hand.held != null) {
            drop();
            return true;
        }
        GrowLook.Memory lies = place.at(mx, my);
        hand.held = lies == null ? in : lies;
        if (hand.held == null) return true;
        takenX = mx;
        takenY = my;
        heldX = (float) mx;
        heldY = (float) my;
        MceSounds.play(SoundEvents.ITEM_PICKUP, 0.8f, 0.4f);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        over(mx, my);
        // a click only takes it; it is put down by the next one
        if (hand.held != null && button == 0 && Math.hypot(mx - takenX, my - takenY) > 6) drop();
        return true;
    }

    private void drop() {
        int skill = hand.skill;
        if (skill < 0) {
            boolean was = !all.free().contains(hand.held);
            if (was) take(hand.held);
            hand.held = null;
            return;
        }
        int to = piece >= 0 && all.in(skill, piece) == null ? piece : -1;
        for (int i = 0; i < all.holds(skill) && to < 0; i++) if (all.in(skill, i) == null) to = i;
        if (to < 0 && piece >= 0 && !all.keep) to = piece;
        if (to < 0) {
            no = 1;
            MceSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 0.6f, 0.3f);
            return;
        }
        if (all.in(skill, to) != hand.held) {
            JsonObject o = new JsonObject();
            o.addProperty("memory", hand.held.text);
            o.addProperty("skill", all.id(skill));
            o.addProperty("at", to);
            PlayView.send("growth", o);
            MceSounds.play(SoundEvents.GLASS_PLACE, 1.3f, 0.7f);
        }
        hand.held = null;
    }

    private void take(GrowLook.Memory m) {
        JsonObject o = new JsonObject();
        o.addProperty("memory", m.text);
        PlayView.send("growth", o);
        MceSounds.play(SoundEvents.GLASS_HIT, 1.2f, 0.6f);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!minecraft.options.keyPlayerList.matches(key, scan) || all.doing.isEmpty())
            return super.keyPressed(key, scan, mods);
        deeds = !deeds;
        MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.6f);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        place.scroll(-(int) Math.signum(sy));
        return true;
    }

    @Override
    public void removed() {
        place.close();
        JsonObject o = new JsonObject();
        o.addProperty("closed", true);
        PlayView.send("growth", o);
        MceSounds.play("night_out", 1.1f, 0.3f);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
