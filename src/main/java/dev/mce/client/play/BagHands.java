package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.runtime.bag.Shelf;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Taking, turning and laying down things, and the picture of the open bags; for the window of the bag and for that of any
 * container (D102, D103). A thing stays where it is until the server has moved it.
 */
final class BagHands {
    private static final int CELL = BagBoard.CELL;

    /** What the pointer carries. */
    private static final class Held {
        final BagPlaces.Place from;
        final ItemStack stack;
        int count;
        boolean turned;

        Held(BagPlaces.Place from, int count, boolean turned) {
            this.from = from;
            this.stack = from.stack().copy();
            this.count = count;
            this.turned = turned;
        }
    }

    private final Minecraft mc = Minecraft.getInstance();
    private final LocalPlayer p = mc.player;
    private final BagView view;
    private final ItemLook looks = new ItemLook();
    BagPlaces places;
    private Held held;
    private float lx = -1, ly;
    private double px, py;
    private boolean pressed;

    BagHands(BagView view) {
        this.view = view;
    }

    /** @return whether other bags are open now, so that all is to be laid out anew */
    boolean tick() {
        boolean other = places.look();
        if (held != null && !same(held.from.stack(), held.stack)) {
            BagPlaces.Place now = places.of(held.from.id());
            if (now == null || !same(now.stack(), held.stack)) held = null;
            else held.count = Math.min(held.count, now.stack().getCount());
        }
        return other;
    }

    boolean pressed() {
        return pressed;
    }

    boolean holds() {
        return held != null;
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.isSameItem(a, b);
    }

    static void sound(float pitch) {
        MceSounds.play(SoundEvents.ARMOR_EQUIP_LEATHER.value(), pitch, 0.5f);
    }

    // --- what is asked of the server ---

    private void ask(String what, String from, JsonObject more) {
        JsonObject o = more == null ? new JsonObject() : more;
        o.addProperty("do", what);
        o.addProperty("from", from);
        PlayView.send("bag", o);
    }

    private static JsonObject of(ItemStack s, int count) {
        JsonObject o = new JsonObject();
        o.addProperty("item", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
        o.addProperty("count", count);
        return o;
    }

    private void put(int count, double mx, double my) {
        BagPlaces.Aim a = places.aim(
                held.stack, held.turned, held.from, count == held.from.stack().getCount(), mx, my);
        if (a == null) {
            if (places.outside(mx, my)) {
                ask("drop", held.from.id(), of(held.stack, count));
                spend(count);
            } else held = null;
            return;
        }
        if (!a.fits() && a.to().startsWith("m")) { // may be a slot that only looks at what is shown to it
            JsonObject o = of(held.stack, count);
            o.addProperty("to", a.to());
            ask("touch", held.from.id(), o);
            return;
        }
        if (!a.fits()) {
            MceSounds.play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f, 0.3f);
            return;
        }
        JsonObject o = of(held.stack, count);
        o.addProperty("to", a.to());
        o.addProperty("x", a.x());
        o.addProperty("y", a.y());
        o.addProperty("turned", held.turned);
        ask("move", held.from.id(), o);
        MceSounds.play(SoundEvents.ITEM_PICKUP, 0.7f, 0.25f);
        spend(count);
    }

    private void spend(int count) {
        held.count -= count;
        if (held.count <= 0) held = null;
    }

    // --- the mouse and the keys, in the units of the screen ---

    /** @return whether it was for the bag */
    boolean click(double x, double y, int button) {
        double mx = x / places.scale, my = y / places.scale;
        if (held != null) {
            put(button == 1 ? 1 : held.count, mx, my);
            return true;
        }
        if (!p.containerMenu.getCarried().isEmpty()) return carried(button, mx, my);
        BagPlaces.Place at = places.at(mx, my);
        if (at == null || at.stack().isEmpty() || button > 1) return at != null && at.kind() != BagPlaces.Kind.WINDOW;
        if (Screen.hasShiftDown()) {
            ask("quick", at.id(), of(at.stack(), at.stack().getCount()));
            MceSounds.play(SoundEvents.ITEM_PICKUP, 0.9f, 0.25f);
            return true;
        }
        int all = at.stack().getCount();
        held = new Held(at, button == 1 && !at.id().equals("r") ? (all + 1) / 2 : all, at.turned());
        MceSounds.play(SoundEvents.ITEM_PICKUP, 1.2f, 0.2f);
        pressed = true;
        px = mx;
        py = my;
        return true;
    }

    /** The window of a mod has given the pointer something by itself: that goes into the bag as well. */
    private boolean carried(int button, double mx, double my) {
        ItemStack s = p.containerMenu.getCarried();
        BagPlaces.Aim a = places.aim(s, false, BagPlaces.CARRIED, true, mx, my);
        if (a == null || a.to().startsWith("m")) return false;
        held = new Held(new BagPlaces.Place("h", -1, 0, 0, 1, 1, false, s, BagPlaces.Kind.WINDOW), s.getCount(), false);
        put(button == 1 ? 1 : s.getCount(), mx, my);
        held = null;
        return true;
    }

    /** It may be dragged, or taken with one click and laid down with another. */
    void release(double x, double y) {
        double mx = x / places.scale, my = y / places.scale;
        if (held != null && pressed && Math.hypot(mx - px, my - py) > 6) put(held.count, mx, my);
        pressed = false;
    }

    boolean key(int key, int scan) {
        if (key == GLFW.GLFW_KEY_ESCAPE && held != null) {
            held = null;
            return true;
        }
        if (view.turn.matches(key, scan) && held != null) {
            held.turned = !held.turned;
            sound(1.4f);
            return true;
        }
        double k = mc.getWindow().getGuiScale() * places.scale;
        BagPlaces.Place at = places.at(mc.mouseHandler.xpos() / k, mc.mouseHandler.ypos() / k);
        if (held != null || at == null || at.stack().isEmpty()) return false;
        if (mc.options.keyDrop.matches(key, scan)) {
            ask(
                    "drop",
                    at.id(),
                    of(at.stack(), Screen.hasControlDown() ? at.stack().getCount() : 1));
            return true;
        }
        for (int i = 0; i < 10; i++) {
            var hot = i < 9 ? mc.options.keyHotbarSlots[i] : mc.options.keySwapOffhand;
            if (!hot.matches(key, scan)) continue;
            JsonObject o = of(at.stack(), at.stack().getCount());
            o.addProperty("to", i < 9 ? "s" + i : "s40");
            ask("move", at.id(), o);
            return true;
        }
        return false;
    }

    // --- the picture ---

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private BagPlaces.Place at(int mouseX, int mouseY) {
        return held == null ? places.at(mouseX / places.scale, mouseY / places.scale) : null;
    }

    /** @param t how far the bags have come, 1 and more: all is open */
    void boards(GuiGraphics g, int mouseX, int mouseY, float t) {
        float k = places.scale, mx = mouseX / k, my = mouseY / k;
        if (lx < 0) {
            lx = places.middle();
            ly = my;
        }
        float follow = 1 - (float) Math.pow(0.6, mc.getTimer().getRealtimeDeltaTicks() * 2);
        lx += (mx - lx) * follow;
        ly += (my - ly) * follow;
        BagPlaces.Place at = at(mouseX, mouseY);
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        for (int i = 0; i < places.boards.size(); i++) {
            BagBoard b = places.boards.get(i);
            float come = ease(t - i * 0.12f);
            int off = Math.round((1 - come) * 60);
            b.y += off;
            b.draw(g, ease((t - 0.45f) * 1.6f));
            if (come > 0.6f) things(g, i, off, at);
            b.dark(g, lx, ly, 0.62f + 0.38f * (1 - ease(t - 0.5f)), k);
            b.y -= off;
        }
        single(g, at);
        g.pose().popPose();
    }

    /** What lies over everything: the belt, what the pointer carries, what a thing is. */
    void over(GuiGraphics g, int mouseX, int mouseY, float partial) {
        view.belt.drawIn(g, partial, held == null ? null : held.from.id());
        BagPlaces.Place at = at(mouseX, mouseY);
        if (held != null) {
            g.pose().pushPose();
            g.pose().scale(places.scale, places.scale, 1);
            carry(g, mouseX / places.scale, mouseY / places.scale);
            g.pose().popPose();
            Keys.row(g, mc.font, g.guiWidth() / 2, 12, 1, List.of(new Keys.Does(view.turn, I18n.get("mce.bag.turn"))));
        } else if (at != null
                && at.kind() != BagPlaces.Kind.WINDOW
                && !at.stack().isEmpty()) g.renderTooltip(mc.font, at.stack(), mouseX, mouseY);
    }

    private void things(GuiGraphics g, int board, int off, BagPlaces.Place at) {
        for (BagPlaces.Place o : places.all) {
            if (o.board() != board || o.stack().isEmpty()) continue;
            int y = o.y() + off;
            boolean mine = held != null && held.from.id().equals(o.id());
            boolean lit = at != null && at.id().equals(o.id());
            if (lit) frame(g, o.x(), y, o.w(), o.h(), 0xFFFFE2A0, 0x38FFD68C);
            looks.draw(g, p, o.stack(), o.x(), y, o.w(), o.h(), o.turned(), mine ? 0.3f : 1);
            if (!mine) ItemLook.count(g, o.stack(), o.x(), y, o.w(), o.h());
        }
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int line, int fill) {
        int x1 = x + w * CELL + 1, y1 = y + h * CELL + 1;
        g.fill(x, y, x1, y1, fill);
        g.fill(x, y, x1, y + 1, line);
        g.fill(x, y1 - 1, x1, y1, line);
        g.fill(x, y + 1, x + 1, y1 - 1, line);
        g.fill(x1 - 1, y + 1, x1, y1 - 1, line);
    }

    /** Armour, the second hand, the backpack, crafting. */
    private void single(GuiGraphics g, BagPlaces.Place at) {
        for (BagPlaces.Place o : places.all) {
            if (o.kind() != BagPlaces.Kind.OWN) continue;
            boolean lit = at != null && at.id().equals(o.id()) || held != null && places.takes(o, held.stack);
            BeltArt.styled(g, lit ? "pocket_on" : "pocket", o.x(), o.y() - 2, 20, 23);
            if (!o.stack().isEmpty()) {
                boolean mine = held != null && held.from.id().equals(o.id());
                looks.draw(g, p, o.stack(), o.x(), o.y(), 1, 1, false, mine ? 0.3f : 1);
                if (!mine) ItemLook.count(g, o.stack(), o.x(), o.y(), 1, 1);
            } else places.ghost(g, o);
        }
    }

    private void carry(GuiGraphics g, float mx, float my) {
        BagPlaces.Aim a = places.aim(
                held.stack,
                held.turned,
                held.from,
                held.count == held.from.stack().getCount(),
                mx,
                my);
        g.pose().pushPose();
        g.pose().translate(0, 0, 230);
        var size = places.size(held.stack);
        int w = held.turned ? size.height() : size.width(), h = held.turned ? size.width() : size.height();
        if (a != null && a.board() >= 0) {
            BagBoard b = places.boards.get(a.board());
            int c = !a.fits() ? 0xFFFF6A5C : a.swaps() ? 0xFFFFC860 : 0xFF9FE0A0;
            frame(g, b.x + a.x() * CELL, b.y + a.y() * CELL, w, h, c, c & 0x44FFFFFF);
        } else {
            BagPlaces.Place o = places.at(mx, my);
            if (o != null && o.kind() == BagPlaces.Kind.WINDOW && places.takes(o, held.stack))
                g.fill(o.x() + 2, o.y() + 2, o.x() + 18, o.y() + 18, 0x669FE0A0);
        }
        int x = Math.round(mx - w * CELL / 2f), y = Math.round(my - h * CELL / 2f);
        looks.draw(g, p, held.stack, x, y, w, h, held.turned, 1);
        ItemLook.count(g, held.stack.copyWithCount(held.count), x, y, w, h);
        g.pose().popPose();
    }

    /** What has no place: said in words, as it slows the player down. */
    void loose(GuiGraphics g) {
        Shelf pockets = places.pockets();
        if (pockets.loose.isEmpty()) return;
        String s = I18n.get(
                "mce.bag.loose",
                String.join(
                        ", ",
                        pockets.loose.stream()
                                .map(t -> t.stack.getHoverName().getString())
                                .toList()));
        int y = Math.round(places.looseY * places.scale);
        for (var line : Game.rows(mc.font, s, 180, 3)) {
            Game.centered(g, mc.font, line, places.looseX * places.scale, y, 0xFFFF8A78);
            y += 10;
        }
    }

    void sort() {
        ask("sort", "p", null);
        ask("sort", "b", null);
        sound(0.8f);
    }

    void clear() {
        looks.clear();
    }
}
