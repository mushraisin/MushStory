package dev.mce.client.play;

import dev.mce.data.model.PanelDef;
import dev.mce.data.model.PanelDef.Kind;
import dev.mce.data.model.PanelDef.Part;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/** A window an author has made (D236): its buttons do what the story says, its slots are the real ones of the player. */
final class PanelScreen extends Screen {
    private static final int OUTSIDE = -999;

    final PanelView.Live of;
    private final PanelPaint.Source from;
    private boolean told;

    PanelScreen(PanelView.Live of, PanelPaint.Source from) {
        super(of.def.name().map(n -> Component.literal(from.text().apply(n))).orElse(Component.empty()));
        this.of = of;
        this.from = from;
    }

    /** The topmost one under the mouse that can be used, or -1. */
    private int at(double mx, double my) {
        for (int i = of.def.parts().size() - 1; i >= 0; i--) {
            Part p = of.def.parts().get(i);
            if (of.gone.contains(i) || p.kind() != Kind.BUTTON && p.kind() != Kind.SLOT && p.actions().isEmpty()) continue;
            if (over(p, mx, my)) return i;
        }
        return -1;
    }

    private boolean over(Part p, double mx, double my) {
        int x = p.left(width), y = p.top(height);
        return mx >= x && mx < x + p.width() && my >= y && my < y + p.height();
    }

    /** The place in the inventory window of the game, which is always open behind. */
    private static int place(int slot) {
        if (slot < 9) return 36 + slot;
        return slot < 36 ? slot : slot < 40 ? 44 - slot : 45;
    }

    private void slot(int place, int button, ClickType how) {
        var p = minecraft.player;
        if (p.containerMenu == p.inventoryMenu) minecraft.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, place, button, how, p);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i < 0) {
            boolean beside = of.def.parts().stream().noneMatch(p -> over(p, mx, my));
            if (beside && button < 2 && !minecraft.player.inventoryMenu.getCarried().isEmpty()) slot(OUTSIDE, button, ClickType.PICKUP);
            return true;
        }
        Part p = of.def.parts().get(i);
        if (p.kind() != Kind.SLOT) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            PanelView.clicked(of, i);
        } else if (p.slot() >= 0 && button < 2) slot(place(p.slot()), button, hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        String shut = of.def.key().orElse("");
        boolean same = shut.equals(PanelDef.INVENTORY) ? minecraft.options.keyInventory.matches(key, scan) : shut.equals(PanelView.name(key, scan));
        if (same) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** The server has ended it. */
    void shut() {
        told = true;
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.player.closeContainer(); // what was in the hand of the mouse goes back
    }

    @Override
    public void removed() {
        if (told) return;
        told = true;
        PanelView.closed(of);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, (int) (of.def.dim() * 255) << 24);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int hot = at(mx, my);
        of.draw(g, from, hot);
        ItemStack held = minecraft.player.inventoryMenu.getCarried();
        if (!held.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.renderItem(held, mx - 8, my - 8);
            g.renderItemDecorations(font, held, mx - 8, my - 8);
            g.pose().popPose();
        } else if (hot >= 0 && of.def.parts().get(hot).kind() == Kind.SLOT) {
            ItemStack s = from.slot(of.def.parts().get(hot).slot());
            if (!s.isEmpty()) g.renderTooltip(font, s, mx, my);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
