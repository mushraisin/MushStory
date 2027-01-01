package dev.mce.client.play;

import com.mojang.authlib.GameProfile;
import dev.mce.client.ui.Game;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The journal and the characters of the player, opened from the inventory; neither is there while it is empty (D257). */
public final class InventoryDoors {
    private static final int WIDE = 20, HIGH = 18;
    /** Right of the button of the recipe book. */
    private static final int X = 127, Y = 61, NEXT = 22;

    /** @param any whether something is written in it */
    public record Journal(KeyMapping key, BooleanSupplier any, Runnable open) {}

    private Journal journal;

    void journal(Journal j) {
        journal = j;
    }

    /** Adds them to a window; they stand where {@code left} and {@code top} say now. */
    interface Adds {
        void add(AbstractButton b);
    }

    void into(Adds to, Supplier<int[]> corner) {
        int n = 0;
        if (journal != null && journal.any.getAsBoolean()) to.add(new Door("mce.door.journal", journal.key, new ItemStack(Items.WRITABLE_BOOK), journal.open, () -> false, corner, n++));
        if (RolesView.any()) to.add(new Door("mce.door.roles", null, head(), RolesView::ask, RolesView::fresh, corner, n));
    }

    void onInit(ScreenEvent.Init.Post e) {
        if (e.getScreen() instanceof InventoryScreen s) into(e::addListener, () -> new int[] {s.getGuiLeft() + X, s.getGuiTop() + Y});
    }

    private static ItemStack head() {
        ItemStack s = new ItemStack(Items.PLAYER_HEAD);
        GameProfile me = Minecraft.getInstance().player.getGameProfile();
        s.set(DataComponents.PROFILE, new ResolvableProfile(me));
        return s;
    }

    private static final class Door extends AbstractButton {
        private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("widget/button"),
                LIT = ResourceLocation.withDefaultNamespace("widget/button_highlighted");

        private final ItemStack sign;
        private final Runnable opens;
        private final BooleanSupplier news;
        private final Supplier<int[]> corner;
        private final int n;

        Door(String name, KeyMapping key, ItemStack sign, Runnable opens, BooleanSupplier news, Supplier<int[]> corner, int n) {
            super(0, 0, WIDE, HIGH, Component.translatable(name));
            this.sign = sign;
            this.opens = opens;
            this.news = news;
            this.corner = corner;
            this.n = n;
            boolean has = key != null && !key.isUnbound();
            setTooltip(Tooltip.create(has ? Component.translatable("mce.door.key", getMessage(), key.getTranslatedKeyMessage()) : getMessage()));
        }

        /** The window of the game moves when its recipe book opens. */
        @Override
        public int getX() {
            return corner == null ? 0 : corner.get()[0] + n * NEXT;
        }

        @Override
        public int getY() {
            return corner == null ? 0 : corner.get()[1];
        }

        @Override
        public void onPress() {
            Minecraft.getInstance().player.closeContainer();
            opens.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            g.blitSprite(isHoveredOrFocused() ? LIT : PLAIN, getX(), getY(), width, height);
            g.renderItem(sign, getX() + 2, getY() + 1);
            if (!news.getAsBoolean()) return;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            Game.diamond(g, getX() + width - 3, getY() + 2, 3, Game.gold(), 1);
            g.pose().popPose();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput to) {
            defaultButtonNarrationText(to);
        }
    }
}
