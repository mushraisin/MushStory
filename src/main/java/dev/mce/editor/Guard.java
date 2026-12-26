package dev.mce.editor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A mistake in a window of the editor does not end the game (D194): the window is put aside as it is, with all that is not saved
 * yet, and the author goes back to it.
 */
final class Guard {
    private static final String OURS = Guard.class.getPackageName();

    private Guard() {}

    static void listen() {
        var bus = NeoForge.EVENT_BUS;
        // words stand right on it: they are read over a bright day too
        bus.addListener(ScreenEvent.BackgroundRendered.class, e -> {
            Screen s = e.getScreen();
            if (s.getClass().getPackageName().equals(OURS)) e.getGuiGraphics().fill(0, 0, s.width, s.height, 0x9C05070F);
        });
        // the last ones: whoever takes a click for themselves has done so by then
        bus.addListener(
                EventPriority.LOWEST,
                ScreenEvent.Render.Pre.class,
                e -> guard(e, e.getScreen(), () -> e.getScreen()
                        .renderWithTooltip(e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick())));
        bus.addListener(
                EventPriority.LOWEST,
                ScreenEvent.MouseButtonPressed.Pre.class,
                e -> guard(e, e.getScreen(), () -> e.getScreen().mouseClicked(e.getMouseX(), e.getMouseY(), e.getButton())));
        bus.addListener(
                EventPriority.LOWEST,
                ScreenEvent.MouseButtonReleased.Pre.class,
                e -> guard(e, e.getScreen(), () -> e.getScreen().mouseReleased(e.getMouseX(), e.getMouseY(), e.getButton())));
        bus.addListener(
                EventPriority.LOWEST,
                ScreenEvent.MouseDragged.Pre.class,
                e -> guard(e, e.getScreen(), () -> e.getScreen()
                        .mouseDragged(e.getMouseX(), e.getMouseY(), e.getMouseButton(), e.getDragX(), e.getDragY())));
        bus.addListener(
                EventPriority.LOWEST,
                ScreenEvent.KeyPressed.Pre.class,
                e -> guard(e, e.getScreen(), () -> e.getScreen().keyPressed(e.getKeyCode(), e.getScanCode(), e.getModifiers())));
    }

    private static void guard(ICancellableEvent e, Screen screen, Runnable does) {
        if (!screen.getClass().getPackageName().equals(OURS) || screen instanceof Fallen) return;
        e.setCanceled(true);
        try {
            does.run();
        } catch (RuntimeException | LinkageError x) { // the second: another mod or half of an update
            LogUtils.getLogger().error("The editor window {} has failed", screen.getClass().getSimpleName(), x);
            RenderSystem.disableScissor();
            Minecraft.getInstance().setScreen(new Fallen(screen));
        }
    }

    /** Says what has happened; the window behind it keeps all it has. */
    private static final class Fallen extends Screen {
        private final Screen of;

        Fallen(Screen of) {
            super(Component.translatable("mce.editor.guard.title"));
            this.of = of;
        }

        @Override
        protected void init() {
            int x = width / 2, y = height / 2 + 22;
            addRenderableWidget(new UiButton(Component.translatable("mce.editor.guard.back"), x - 122, y, 118, 18, this::back))
                    .icon(Icon.BACK);
            addRenderableWidget(new UiButton(
                    Component.translatable("mce.editor.guard.leave"), x + 4, y, 118, 18, () -> minecraft.setScreen(null)));
        }

        /** With nothing picked: what has failed was most likely the card of the picked thing. */
        private void back() {
            if (of instanceof TimelineScreen s) s.unpick();
            minecraft.setScreen(of);
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            super.render(g, mx, my, partial);
            int y = height / 2 - 36;
            g.drawCenteredString(font, title, width / 2, y, Ui.red());
            for (String key : new String[] {"kept", "log"}) {
                y += 16;
                g.drawCenteredString(font, Component.translatable("mce.editor.guard." + key), width / 2, y, Ui.text());
            }
        }

        @Override
        public void onClose() {
            back();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
