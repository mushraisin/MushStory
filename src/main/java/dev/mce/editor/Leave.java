package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/** Asks what to do with changes when a window is left; it lies over the window, so nothing in it stops. */
final class Leave {
    private static final int W = 210, LINE = 22;

    private Screen at;
    private Runnable goes = () -> {};
    private List<UiButton> buttons = List.of();

    /** Leaves at once when all is saved. */
    void ask(Screen from, Saver saver, boolean changed, Runnable go) {
        if (!changed) {
            go.run();
            return;
        }
        at = from;
        goes = go;
        int x = (from.width - W) / 2 + 10, y = top(from) + 22;
        buttons = List.of(
                button("save", x, y, Icon.SAVE, () -> saver.leave(go)).primary(),
                button("drop", x, y + LINE, Icon.TRASH, go),
                button("stay", x, y + 2 * LINE, Icon.BACK, () -> {}));
    }

    private static int top(Screen s) {
        return (s.height - 3 * LINE - 28) / 2;
    }

    private UiButton button(String what, int x, int y, Icon icon, Runnable does) {
        return new UiButton(Component.translatable("mce.editor.leave." + what), x, y, W - 20, 18, () -> {
                    at = null;
                    does.run();
                })
                .icon(icon);
    }

    /** What was on its way has arrived while it was asked: there is nothing to decide any more. */
    void saved() {
        if (at == null || at != Minecraft.getInstance().screen) return;
        at = null;
        goes.run();
    }

    boolean open(Screen s) {
        if (at != s) at = null;
        return at != null;
    }

    void onKey(ScreenEvent.KeyPressed.Pre e) {
        if (!open(e.getScreen())) return;
        e.setCanceled(true);
        switch (e.getKeyCode()) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> buttons.get(0).onPress();
            case GLFW.GLFW_KEY_ESCAPE -> at = null;
            default -> {}
        }
    }

    void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!open(e.getScreen())) return;
        e.setCanceled(true);
        for (UiButton b : buttons) if (b.mouseClicked(e.getMouseX(), e.getMouseY(), e.getButton())) return;
    }

    void render(ScreenEvent.Render.Post e) {
        Screen s = e.getScreen();
        if (!open(s)) return;
        GuiGraphics g = e.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 950); // over the help too
        g.fill(0, 0, s.width, s.height, Ui.deep(0x90));
        int x = (s.width - W) / 2, y = top(s);
        Ui.panel(g, x, y, x + W, y + 3 * LINE + 24);
        Ui.panel(g, x, y, x + W, y + 3 * LINE + 24); // twice: no text may show through
        String words = I18n.get("mce.editor.leave");
        g.drawString(font, words, x + (W - font.width(words)) / 2, y + 8, Ui.gold());
        for (UiButton b : buttons) b.render(g, e.getMouseX(), e.getMouseY(), e.getPartialTick());
        g.pose().popPose();
    }
}
