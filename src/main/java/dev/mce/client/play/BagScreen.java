package dev.mce.client.play;

import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.bag.Carried;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ChestMenu;

/** The open bag: the player, their pockets, the backpack, and a chest when one is open (D102). */
final class BagScreen extends Screen implements Aside {
    private static final int OPENS = 9;

    private final BagView view;
    private final ChestMenu chest;
    private final BagHands hands;
    private final LocalPlayer p;
    private BagPlaces places;
    private int age;

    /** @param chest the chest that is open, or null */
    BagScreen(BagView view, ChestMenu chest, Component title) {
        super(title);
        this.view = view;
        this.chest = chest;
        hands = new BagHands(view);
        p = net.minecraft.client.Minecraft.getInstance().player;
    }

    @Override
    protected void init() {
        places = hands.places = new BagPlaces(p, chest, view.belt.rail(), width, height);
        if (chest != null) return;
        int x = Math.round(places.figureX * places.scale), y = Math.round(places.figureEnd * places.scale) + 4;
        addRenderableWidget(new GameButton(Component.translatable("mce.bag.sort"), x, y, 98, 18, hands::sort));
        if (view.purse()) addRenderableWidget(new PurseButton(x + 49, y + 23));
        int low = y + (view.purse() ? 27 + PurseView.HIGH : 23);
        view.doors.into(this::addRenderableWidget, () -> new int[] {x + 28, low});
    }

    @Override
    public void tick() {
        if (age++ == 0) BagHands.sound(1);
        if (p.isDeadOrDying() || Carried.of(p).rules() == null || chest != null && p.containerMenu != chest) {
            onClose();
            return;
        }
        if (hands.tick()) rebuildWidgets(); // another backpack
    }

    // --- the mouse and the keys ---

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(x, y, button) || hands.click(x, y, button) || true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        hands.release(x, y);
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (hands.key(key, scan)) return true;
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        p.closeContainer(); // also what lies in the crafting cells comes back
        super.onClose();
    }

    @Override
    public void removed() {
        hands.clear();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        float t = Mth.clamp((age + partial) / OPENS, 0, 1);
        g.fill(0, 0, width, height, Ui.fade(0xA0060812, t));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        hands.boards(g, mouseX, mouseY, (age + partial) / OPENS);
        g.pose().pushPose();
        g.pose().scale(places.scale, places.scale, 1);
        if (chest == null) {
            places.arrow(g);
            figure(g, mouseX, mouseY);
        }
        g.pose().popPose();
        words(g);
        hands.over(g, mouseX, mouseY, partial);
    }

    private void figure(GuiGraphics g, int mouseX, int mouseY) {
        int x = places.figureX + 22, y = places.figureY;
        InventoryScreen.renderEntityInInventoryFollowsMouse(
                g, x, y, x + 54, y + 122, 52, 0.0625f, mouseX / places.scale, mouseY / places.scale, p);
    }

    private void words(GuiGraphics g) {
        for (int i = 0; i < places.boards.size(); i++) {
            BagBoard b = places.boards.get(i);
            String name = places.name(i, title);
            int x = Math.round((b.x + b.wide * BagBoard.CELL / 2f) * places.scale);
            int y = Math.round((b.y - BagBoard.RIM - (b.lid() ? BagBoard.LID + 6 : 0)) * places.scale) - 11;
            Game.centered(g, font, name, x, y, Game.text());
        }
        hands.loose(g);
    }
}
