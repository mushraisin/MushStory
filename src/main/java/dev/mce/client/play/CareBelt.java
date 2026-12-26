package dev.mce.client.play;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Wounds.Cure;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** The medicines the player has with them, in a row like the hotbar (D98). */
final class CareBelt {
    private static final int CELL = 24, HIGH = 22;

    /** A medicine and how much there is of it. */
    record Slot(Cure cure, ItemStack item) {}

    private final List<Cure> known;
    private final boolean free;
    private final Predicate<Cure> helps;
    private final List<Slot> slots = new ArrayList<>();
    private Cure chosen;

    /** @param free all of them are there, as an author only looks */
    CareBelt(List<Cure> known, boolean free, Predicate<Cure> helps) {
        this.known = known;
        this.free = free;
        this.helps = helps;
    }

    void look() {
        slots.clear();
        for (Cure c : known) {
            ItemStack item = free ? new ItemStack(BuiltInRegistries.ITEM.get(c.item())) : bag(c);
            if (!item.isEmpty()) slots.add(new Slot(c, item));
        }
        if (slots.stream().noneMatch(s -> s.cure == chosen)) chosen = null;
        if (chosen == null || !helps.test(chosen))
            slots.stream()
                    .map(Slot::cure)
                    .filter(helps)
                    .min(Comparator.comparingInt(c -> c.taken() ? 2 : c.power() == 0 ? 1 : 0))
                    .ifPresent(c -> chosen = c);
    }

    private static ItemStack bag(Cure c) {
        var p = Minecraft.getInstance().player;
        ItemStack out = ItemStack.EMPTY;
        List<ItemStack> all = new ArrayList<>(p.getInventory().items);
        all.add(p.getOffhandItem());
        for (ItemStack s : all) {
            if (s.isEmpty() || !BuiltInRegistries.ITEM.getKey(s.getItem()).equals(c.item())) continue;
            if (out.isEmpty()) out = s.copy();
            else out.grow(s.getCount());
        }
        return out;
    }

    boolean has(Cure c) {
        return slots.stream().anyMatch(s -> s.cure == c);
    }

    boolean empty() {
        return slots.isEmpty();
    }

    void choose(Cure c) {
        chosen = c;
    }

    /** @param by how many places further */
    void step(int by) {
        if (slots.isEmpty()) return;
        int at = 0;
        while (at < slots.size() - 1 && slots.get(at).cure != chosen) at++;
        chosen = slots.get(Math.floorMod(at + by, slots.size())).cure;
    }

    void key(int number) {
        if (number >= 0 && number < slots.size()) chosen = slots.get(number).cure;
    }

    Cure chosen() {
        return chosen;
    }

    ItemStack item() {
        return slots.stream()
                .filter(s -> s.cure == chosen)
                .map(Slot::item)
                .findFirst()
                .orElse(ItemStack.EMPTY);
    }

    private int left(int width) {
        return (width - slots.size() * CELL) / 2;
    }

    private static int top(int height) {
        return height - 58;
    }

    /** @return the one under the cursor or null */
    Slot over(int width, int height, double mx, double my) {
        int i = Mth.floor((mx - left(width)) / CELL);
        return my < top(height) - 2 || my > top(height) + HIGH || i < 0 || i >= slots.size() ? null : slots.get(i);
    }

    void draw(GuiGraphics g, Font font, int mx, int my, float a, float words) {
        int x0 = left(g.guiWidth()), y0 = top(g.guiHeight());
        if (slots.isEmpty()) {
            Game.centered(g, font, I18n.get("mce.wound.nothing"), g.guiWidth() / 2f, y0 + 7, Ui.text(Game.calm(), a));
            return;
        }
        Slot over = over(g.guiWidth(), g.guiHeight(), mx, my);
        Game.slip(g, x0 - 7, y0 - 6, x0 + slots.size() * CELL + 7, y0 + HIGH + 7, a);
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            int x = x0 + i * CELL + 1, y = y0;
            boolean mine = s.cure == chosen, can = helps.test(s.cure);
            g.fill(x, y, x + HIGH, y + HIGH, Ui.fade(mine ? 0xFF1C3E6E : 0xFF0B1426, a));
            int edge = mine ? Game.shine() : s == over ? Game.calm() : 0xFF20304C;
            int c = Ui.fade(edge, a);
            g.fill(x, y, x + HIGH, y + 1, c);
            g.fill(x, y + HIGH - 1, x + HIGH, y + HIGH, c);
            g.fill(x, y + 1, x + 1, y + HIGH - 1, c);
            g.fill(x + HIGH - 1, y + 1, x + HIGH, y + HIGH - 1, c);
            if (a < 0.5f) continue;
            g.renderItem(s.item, x + 3, y + 3);
            if (!free) g.renderItemDecorations(font, s.item, x + 3, y + 3);
            if (!can) { // it would do nothing now
                g.pose().pushPose();
                g.pose().translate(0, 0, 250);
                g.fill(x + 1, y + 1, x + HIGH - 1, y + HIGH - 1, 0xA0070C18);
                g.pose().popPose();
            }
        }
        Slot told = over != null
                ? over
                : slots.stream().filter(s -> s.cure == chosen).findFirst().orElse(null);
        if (told == null || words < 0.05f) return;
        String name = told.item.getHoverName().getString(), about = about(told);
        int cx = g.guiWidth() / 2, y = y0 - 32;
        Game.centered(g, font, name, cx, y, Ui.text(Game.bright(), a * words));
        Ui.centered(g, font, about, cx, y + 11, Ui.text(Game.calm(), a * words));
    }

    /** What it is for: its own words, or what the rules of the author say. */
    private static String about(Slot s) {
        String own = s.item.getDescriptionId() + ".about";
        if (I18n.exists(own)) return I18n.get(own);
        if (s.cure.taken()) return I18n.get("mce.wound.for.drink");
        return I18n.get("mce.wound.for." + s.cure.kind().map(k -> k.id).orElse("any"));
    }
}
