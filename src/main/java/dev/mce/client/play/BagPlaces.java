package dev.mce.client.play;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.bag.Shelf;
import dev.mce.runtime.bag.Size;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Where everything is in {@link BagScreen}; the names of places are those of {@code BagMoves}. */
final class BagPlaces {
    /** Among cells; a pocket of its own; on the belt; a slot in the window of a container, which draws itself. */
    enum Kind {
        CELLS,
        OWN,
        BELT,
        WINDOW
    }

    /**
     * @param board which of {@link #boards}, -1: a pocket of its own
     * @param w in cells
     */
    record Place(String id, int board, int x, int y, int w, int h, boolean turned, ItemStack stack, Kind kind) {
        boolean over(double mx, double my) {
            return mx >= x && my >= y && mx < x + w * BagBoard.CELL && my < y + h * BagBoard.CELL;
        }
    }

    /** @param to the place, or {@code p} and {@code b} for cells */
    record Aim(String to, int board, int x, int y, boolean fits, boolean swaps) {}

    static final Place CARRIED = new Place("h", -1, 0, 0, 1, 1, false, ItemStack.EMPTY, Kind.WINDOW);
    /** So much room the belt needs below. */
    static final int BELOW = 46;

    private static final int CELL = BagBoard.CELL, GAP = 12, FIGURE = 98, DEEP = 122;
    private static final EquipmentSlot[] WORN = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] GHOSTS = {"helmet", "chestplate", "leggings", "boots"};

    final List<BagBoard> boards = new ArrayList<>();
    /** What each of them is: p, b or m. */
    private final List<String> kinds = new ArrayList<>();

    final List<Place> all = new ArrayList<>();
    float scale = 1;
    int figureX, figureY, figureEnd, looseX, looseY;

    private final LocalPlayer p;
    private final ChestMenu chest;
    /** The window of a container over the bags, or null. */
    private final AbstractContainerScreen<?> window;

    private final int width, height;
    private int craftX, craftY;
    private Shelf pockets, back;
    private final boolean rail;
    private ItemStack worn;

    /**
     * @param rail how the hotbar looks
     * @param width of the screen, as its height
     */
    BagPlaces(LocalPlayer p, ChestMenu chest, boolean rail, int width, int height) {
        this(p, chest, null, rail, width, height);
        lay();
        look();
    }

    private BagPlaces(LocalPlayer p, ChestMenu chest, AbstractContainerScreen<?> window, boolean rail, int width, int height) {
        this.p = p;
        this.rail = rail;
        this.chest = chest;
        this.window = window;
        this.width = width;
        this.height = height;
        Carried c = Carried.of(p);
        worn = c.back();
        if (chest != null) board("m", new BagBoard("chest", 9, chest.getRowCount()));
        board("p", BagBoard.pockets(c.rules().width(), c.rules().height()));
        c.pack(worn).ifPresent(k -> board("b", new BagBoard(k.look().id, k.width(), k.height())));
    }

    /**
     * Under the window of a container and beside it (D103).
     *
     * @param end where the window ends
     */
    static BagPlaces under(AbstractContainerScreen<?> s, int end, LocalPlayer p, boolean rail, int width, int height) {
        BagPlaces to = new BagPlaces(p, null, s, rail, width, height);
        to.layUnder(s.getGuiLeft(), s.getGuiLeft() + s.getXSize(), end);
        to.look();
        return to;
    }

    private void layUnder(int left, int right, int end) {
        BagBoard pockets = boards.getFirst(), pack = boards.size() > 1 ? boards.getLast() : null;
        int low = height - BELOW;
        scale = Math.min(1, (low - end - 1f) / pockets.height());
        if (pack != null)
            scale = Math.min(scale, Math.min((width - right - 14f) / pack.width(), (low - 6f) / pack.height()));
        scale = Math.max(0.4f, scale);
        pockets.x = Math.round(((left + right) / 2f) / scale) - pockets.wide * CELL / 2;
        pockets.y = Math.round((end + 1) / scale) + BagBoard.RIM;
        if (pack != null) {
            pack.x = Math.round((right + 10) / scale) + BagBoard.RIM;
            int bottom = Math.min(Math.round(low / scale), pockets.y + pockets.high * CELL + BagBoard.RIM);
            pack.y = Math.max(bottom - BagBoard.RIM - pack.high * CELL, BagBoard.RIM + BagBoard.LID + 4);
        }
        looseX = pockets.x - BagBoard.RIM - 50;
        looseY = pockets.y + 34;
    }

    private void lay() {
        int craft = chest == null ? 56 : 0;
        int wide = (chest == null ? FIGURE : 0) - (chest == null ? 0 : GAP), high = chest == null ? DEEP + 44 : 0;
        for (int i = 0; i < boards.size(); i++) {
            wide += GAP + boards.get(i).width();
            high = Math.max(high, boards.get(i).height() + 14 + (kinds.get(i).equals("p") ? craft : 0));
        }
        scale = Math.min(1, Math.min((width - 12f) / wide, (height - BELOW - 8f) / high));
        int w = (int) (width / scale), h = (int) ((height - BELOW) / scale), x = (w - wide) / 2;
        if (chest == null) {
            figureX = x;
            figureY = Math.max(6, (h - DEEP - 44) / 2);
            figureEnd = figureY + DEEP;
            x += FIGURE + GAP;
        }
        for (int i = 0; i < boards.size(); i++) {
            BagBoard b = boards.get(i);
            int below = kinds.get(i).equals("p") ? craft : 0, top = Math.max(12, (h - b.height() - below) / 2 + 6);
            b.x = x + BagBoard.RIM;
            b.y = top + b.height() - BagBoard.RIM - b.high * CELL;
            if (kinds.get(i).equals("p")) {
                craftX = b.x + (b.wide * CELL - 88) / 2;
                craftY = b.y + b.high * CELL + BagBoard.RIM + 10;
                looseX = b.x + b.wide * CELL / 2;
                looseY = craftY + (chest == null ? 48 : 0);
            }
            x += b.width() + GAP;
        }
    }

    private void board(String kind, BagBoard b) {
        kinds.add(kind);
        boards.add(b);
    }

    /** @return whether the bags are others than before */
    boolean look() {
        Carried c = Carried.of(p);
        if (c.rules() == null) return false;
        boolean other = !ItemStack.isSameItem(worn, c.back());
        pockets = c.pockets(p.getInventory());
        back = c.inside();
        all.clear();
        if (other) return true;
        for (int i = 0; i < boards.size(); i++) {
            BagBoard b = boards.get(i);
            switch (kinds.get(i)) {
                case "p" -> {
                    for (Shelf.Thing t : pockets.all) all.add(lying("p" + t.slot, i, b, t));
                }
                case "b" -> {
                    for (int n = 0; back != null && n < back.all.size(); n++)
                        all.add(lying("b" + n, i, b, back.all.get(n)));
                }
                default -> {
                    for (Slot s : chest.slots)
                        if (s.container != p.getInventory())
                            all.add(new Place(
                                    "m" + s.index,
                                    i,
                                    b.x + s.index % 9 * CELL,
                                    b.y + s.index / 9 * CELL,
                                    1,
                                    1,
                                    false,
                                    s.getItem(),
                                    Kind.CELLS));
                }
            }
        }
        BeltRow row = BeltRow.of(p, rail, width);
        for (BeltRow.Place o : row.all) hand("s" + o.slot(), row, o, p.getInventory().getItem(o.slot()));
        hand("s40", row, row.hand, p.getOffhandItem());
        if (window != null) window();
        for (int i = 0; i < pockets.loose.size(); i++) { // what has no place can still be taken
            Shelf.Thing t = pockets.loose.get(i);
            one("p" + t.slot, looseX - pockets.loose.size() * 11 + i * 22, looseY + 32, t.stack);
        }
        if (chest != null || window != null) return false;
        for (int i = 0; i < 4; i++) one("s" + (39 - i), figureX, figureY + i * 24, p.getItemBySlot(WORN[i]));
        one("w", figureX + 78, figureY, c.back());
        one("g", figureX + 78, figureY + 24, c.belt());
        for (int i = 0; i < 4; i++)
            one(
                    "c" + i,
                    craftX + i % 2 * 22,
                    craftY + i / 2 * 23,
                    p.inventoryMenu.getSlot(1 + i).getItem());
        one("r", craftX + 68, craftY + 12, p.inventoryMenu.getSlot(0).getItem());
        return false;
    }

    /** The slots that are not of the player; ours are a dot wider on each side. */
    private void window() {
        for (Slot s : window.getMenu().slots) {
            if (s.container == p.getInventory() || !s.isActive()) continue;
            int x = Math.round((window.getGuiLeft() + s.x + 8) / scale) - CELL / 2;
            int y = Math.round((window.getGuiTop() + s.y + 8) / scale) - CELL / 2;
            ItemStack in = s.mayPickup(p) ? s.getItem() : ItemStack.EMPTY;
            all.add(new Place("m" + s.index, -1, x, y, 1, 1, false, in, Kind.WINDOW));
        }
    }

    private static Place lying(String id, int board, BagBoard b, Shelf.Thing t) {
        return new Place(
                id, board, b.x + t.x * CELL, b.y + t.y * CELL, t.width(), t.height(), t.turned, t.stack, Kind.CELLS);
    }

    private void one(String id, int x, int y, ItemStack s) {
        all.add(new Place(id, -1, x, y, 1, 1, false, s, Kind.OWN));
    }

    /** The belt is not scaled: its places are counted back. */
    private void hand(String id, BeltRow row, BeltRow.Place at, ItemStack s) {
        int x = Math.round((row.from(width) + at.x()) / scale), y = Math.round(row.top(height) / scale);
        all.add(new Place(id, -1, x, y, 1, 1, false, s, Kind.BELT));
    }

    Shelf pockets() {
        return pockets;
    }

    Size size(ItemStack s) {
        return Size.of(s, Carried.of(p).rules());
    }

    Place of(String id) {
        for (Place o : all) if (o.id.equals(id)) return o;
        return null;
    }

    Place at(double mx, double my) {
        for (Place o : all) if (o.over(mx, my)) return o;
        return null;
    }

    boolean outside(double mx, double my) {
        for (BagBoard b : boards) if (b.near(mx, my)) return false;
        if (window != null)
            return (mx * scale < window.getGuiLeft() || mx * scale > window.getGuiLeft() + window.getXSize())
                    && my * scale < height - BELOW;
        return (chest != null || mx < figureX || mx > figureX + FIGURE || my > figureEnd)
                && my * scale < height - BELOW - 2;
    }

    float middle() {
        BagBoard b = boards.getLast();
        return b.x + b.wide * CELL / 2f;
    }

    String name(int i, Component title) {
        return switch (kinds.get(i)) {
            case "p" -> I18n.get("mce.bag.pockets");
            case "b" -> worn.getHoverName().getString();
            default -> title.getString();
        };
    }

    /** Whether this place for one thing may have it. */
    boolean takes(Place to, ItemStack s) {
        Carried c = Carried.of(p);
        char k = to.id.charAt(0);
        int n = to.id.length() > 1 ? Integer.parseInt(to.id.substring(1)) : 0;
        return switch (k) {
            case 'w' -> c.pack(s).isPresent();
            case 'g' -> c.girdle(s).isPresent();
            case 'c' -> true;
            case 'r' -> false;
            case 'm' -> p.containerMenu.getSlot(n).mayPlace(s);
            case 's' -> n >= 36 && n < 40 ? s.canEquip(WORN[39 - n], p) : c.takes(p.getInventory(), n, s);
            default -> false;
        };
    }

    /** What the thing at the pointer would be laid on; null: nothing. */
    Aim aim(ItemStack s, boolean turned, Place from, boolean whole, double mx, double my) {
        for (int i = 0; i < boards.size(); i++) {
            BagBoard b = boards.get(i);
            String kind = kinds.get(i);
            if (kind.equals("m") || !b.near(mx, my)) continue;
            Shelf on = kind.equals("p") ? pockets : back;
            Size z = size(s);
            int w = turned ? z.height() : z.width(), h = turned ? z.width() : z.height();
            int x = (int) Math.round((mx - b.x) / CELL - w / 2.0), y = (int) Math.round((my - b.y) / CELL - h / 2.0);
            x = Math.clamp(x, 0, Math.max(0, b.wide - w));
            y = Math.clamp(y, 0, Math.max(0, b.high - h));
            boolean fits = w <= b.wide
                    && h <= b.high
                    && (kind.equals("p") || Carried.of(p).packs(s));
            var in = new ArrayList<>(on.under(x, y, w, h));
            if (whole && from.board == i) in.removeIf(t -> b.x + t.x * CELL == from.x && b.y + t.y * CELL == from.y);
            boolean merges = in.size() == 1
                    && ItemStack.isSameItemSameComponents(in.getFirst().stack, s)
                    && in.getFirst().stack.getCount() < s.getMaxStackSize();
            boolean swaps = in.size() == 1 && !merges && whole;
            return new Aim(kind, i, x, y, fits && (in.isEmpty() || merges || swaps), swaps);
        }
        Place at = at(mx, my);
        return at == null || at.id.startsWith("p") ? null : new Aim(at.id, -1, 0, 0, takes(at, s), false);
    }

    // --- small pictures ---

    /** What may come here, as a shadow. */
    void ghost(GuiGraphics g, Place o) {
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, 0.5f);
        int n = o.id.startsWith("s") ? Integer.parseInt(o.id.substring(1)) : -1;
        String file = n >= 36 && n < 40 ? GHOSTS[39 - n] : null;
        if (file != null)
            g.blit(
                    ResourceLocation.withDefaultNamespace("textures/item/empty_armor_slot_" + file + ".png"),
                    o.x + 2,
                    o.y + 2,
                    0,
                    0,
                    16,
                    16,
                    16,
                    16);
        else if (o.id.equals("w") || o.id.equals("g")) {
            g.setColor(0.35f, 0.45f, 0.7f, 0.4f);
            g.blit(
                    ResourceLocation.fromNamespaceAndPath(
                            "mce", "textures/item/" + (o.id.equals("w") ? "backpack" : "leather_belt") + ".png"),
                    o.x + 2,
                    o.y + 2,
                    0,
                    0,
                    16,
                    16,
                    16,
                    16);
        }
        g.setColor(1, 1, 1, 1);
    }

    /** From the crafting cells to what comes of them. */
    void arrow(GuiGraphics g) {
        int x = craftX + 48, y = craftY + 19;
        for (int i = 0; i < 2; i++) {
            int c = i == 0 ? 0xFF0B0E1C : 0xFF8492BA, d = 1 - i;
            g.fill(x + d, y + 1 + d, x + 9 + d, y + 3 + d, c);
            for (int k = 0; k < 4; k++) g.fill(x + 8 + k + d, y - 2 + k + d, x + 9 + k + d, y + 6 - k + d, c);
        }
    }
}
