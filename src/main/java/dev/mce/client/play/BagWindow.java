package dev.mce.client.play;

import dev.mce.client.ui.CutWindow;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Paints;
import dev.mce.runtime.bag.Carried;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * The bag at the window of any container, of the game or of another mod (D103). The window works as ever and draws
 * itself: only the part with the slots of the player is left out, and the pockets and the backpack take its place. Nothing
 * has to be known of the mod. A window that is built in another way stays whole.
 */
final class BagWindow {
    private static final int EDGE = 7, OPENS = 9;

    private final BagView view;
    private final WindowPaint paint = new WindowPaint();

    private AbstractContainerScreen<?> on;
    private BagHands hands;
    private int cut, left, age;

    BagWindow(BagView view) {
        this.view = view;
    }

    boolean on() {
        return on != null && Minecraft.getInstance().screen == on;
    }

    void forget() {
        paint.clear();
    }

    private static boolean ours(Slot s) {
        return s.container instanceof Inventory && s.getContainerSlot() < Inventory.INVENTORY_SIZE;
    }

    private static boolean game(AbstractContainerScreen<?> s) {
        return s.getClass().getName().startsWith("net.minecraft.");
    }

    /** Where the slots of the player begin, seen from the top of the window; -1 when they are not at its lower end. */
    private static int line(AbstractContainerScreen<?> s) {
        int first = Integer.MAX_VALUE, last = 0, many = 0;
        for (Slot o : s.getMenu().slots) {
            if (ours(o)) {
                many++;
                first = Math.min(first, o.y);
            } else if (o.isActive()) last = Math.max(last, o.y + 17);
        }
        if (many < 27 || last > first || first > s.getYSize()) return -1;
        boolean words = s instanceof AnvilScreen || !game(s); // there may be some beside the heading of the slots
        return Math.max(first - (words ? 4 : 13), Math.min(last + 3, first - 1));
    }

    /** The window goes aside before it is laid out: it only knows of a smaller screen. */
    void onBefore(ScreenEvent.Init.Pre e) {
        on = null;
        LocalPlayer p = Minecraft.getInstance().player;
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> s) || !view.active() || p == null) return;
        if (s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen) return;
        ((CutWindow) s).mce$cut(-1);
        if (s instanceof MerchantScreen) return; // its list goes on beside the slots of the player
        cut = line(s);
        if (cut < 0) return;
        Carried c = Carried.of(p);
        int pack = c.pack(c.back())
                .map(k -> k.width() * BagBoard.CELL + 2 * BagBoard.RIM + 16)
                .orElse(0);
        int aside = Math.min(pack + (s.getXSize() - s.width) / 2, (s.width - s.getXSize()) / 2 - 6);
        int all = cut + EDGE + 1 + c.rules().height() * BagBoard.CELL + 2 * BagBoard.RIM;
        int top = Math.max(4, (s.height - BagPlaces.BELOW - all) / 2);
        on = s;
        s.width -= 2 * Math.max(0, aside);
        s.height = Math.min(s.height, s.getYSize() + 2 * top);
    }

    void onAfter(ScreenEvent.Init.Post e) {
        if (on == null || e.getScreen() != on) return;
        for (var w : e.getListenersList())
            if (w instanceof AbstractWidget b
                    && b.visible
                    && b.getY() + b.getHeight() > on.getGuiTop() + cut + EDGE + 2) {
                on = null; // something of its own is beside the slots of the player
                return;
            }
        ((CutWindow) on).mce$cut(cut);
        if (hands == null) {
            hands = new BagHands(view);
            age = 0;
        }
        lay();
        BagBoard b = hands.places.boards.getFirst();
        int x = Math.round((b.x - BagBoard.RIM) * hands.places.scale) - 74,
                y = Math.round(b.y * hands.places.scale) - 6;
        e.addListener(new GameButton(Component.translatable("mce.bag.sort"), x, y, 68, 18, hands::sort));
        if (view.purse()) e.addListener(new PurseButton(x + 34, y + 23));
    }

    private void lay() {
        var w = Minecraft.getInstance().getWindow();
        left = on.getGuiLeft();
        hands.places = BagPlaces.under(
                on,
                on.getGuiTop() + cut + EDGE,
                Minecraft.getInstance().player, view.belt.rail(),
                w.getGuiScaledWidth(),
                w.getGuiScaledHeight());
    }

    private void again() {
        var w = Minecraft.getInstance().getWindow();
        on.resize(Minecraft.getInstance(), w.getGuiScaledWidth(), w.getGuiScaledHeight());
    }

    void onClosing(ScreenEvent.Closing e) {
        if (e.getScreen() != on) return;
        on = null;
        if (hands != null) hands.clear();
        hands = null;
    }

    void tick() {
        if (!on()) return;
        if (age++ == 0) BagHands.sound(1);
        if (hands.tick()) again();
    }

    // --- the picture ---

    private boolean painted(net.minecraft.client.gui.screens.Screen s) {
        return s instanceof AbstractContainerScreen<?>
                && !(s instanceof CreativeModeInventoryScreen)
                && view.active()
                && paint.ready();
    }

    private static void paint(GuiGraphics g, Paints p) {
        ((Paints.Painted) g).mce$paint(p);
    }

    void onDraw(ScreenEvent.Render.Pre e) {
        GuiGraphics g = e.getGuiGraphics();
        if (on() && e.getScreen() == on) { // the rest of the screen, that the window does not know of
            g.fillGradient(on.width, 0, g.guiWidth(), on.height, 0xC0101010, 0xD0101010);
            g.fill(0, on.height, g.guiWidth(), g.guiHeight(), 0xD0101010);
        }
        if (painted(e.getScreen())) paint(g, paint);
    }

    void onSlots(ContainerScreenEvent.Render.Foreground e) {
        if (!on() || e.getContainerScreen() != on) return;
        if (left != on.getGuiLeft()) lay(); // the book of recipes was opened
        GuiGraphics g = e.getGuiGraphics();
        paint(g, null);
        g.pose().pushPose();
        g.pose().translate(-on.getGuiLeft(), -on.getGuiTop(), 0);
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        hands.boards(g, e.getMouseX(), e.getMouseY(), (age + partial) / OPENS);
        hands.loose(g);
        g.pose().popPose();
        if (painted(on)) paint(g, paint);
    }

    void onDrawn(ScreenEvent.Render.Post e) {
        paint(e.getGuiGraphics(), null);
        if (on() && e.getScreen() == on)
            hands.over(e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick());
    }

    // --- the mouse and the keys ---

    void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!on() || e.getScreen() != on) return;
        if (!hands.holds()) // a button of the window that lies over a slot comes first
        for (var w : on.children())
                if (w instanceof AbstractWidget b
                        && b.active
                        && b.visible
                        && b.isMouseOver(e.getMouseX(), e.getMouseY())) return;
        if (hands.click(e.getMouseX(), e.getMouseY(), e.getButton())) e.setCanceled(true);
    }

    void onRelease(ScreenEvent.MouseButtonReleased.Pre e) {
        if (!on() || e.getScreen() != on || !hands.pressed()) return;
        hands.release(e.getMouseX(), e.getMouseY());
        e.setCanceled(true);
    }

    void onKey(ScreenEvent.KeyPressed.Pre e) {
        if (!on() || e.getScreen() != on) return;
        if (on.getFocused() instanceof net.minecraft.client.gui.components.EditBox b && b.canConsumeInput()) return;
        if (hands.key(e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
    }
}
