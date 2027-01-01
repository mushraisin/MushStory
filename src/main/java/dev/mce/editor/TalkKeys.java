package dev.mce.editor;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** What the keys do while a line of a talk is being written. */
final class TalkKeys {
    private TalkKeys() {}

    static boolean write(TalkHand on, int key, boolean ctrl, boolean shift) {
        if (ctrl && key == GLFW.GLFW_KEY_A) {
            on.ink.mark = 0;
            on.ink.put(on.ink.text.length(), true);
        } else if (ctrl && (key == GLFW.GLFW_KEY_C || key == GLFW.GLFW_KEY_X)) {
            if (!on.ink.marked().isEmpty()) Minecraft.getInstance().keyboardHandler.setClipboard(on.ink.marked());
            if (key == GLFW.GLFW_KEY_X && !on.ink.marked().isEmpty()) on.typed(() -> on.ink.type(""));
        } else if (ctrl && key == GLFW.GLFW_KEY_V) on.paste(Minecraft.getInstance().keyboardHandler.getClipboard());
        else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)
            on.ink.go(key == GLFW.GLFW_KEY_LEFT ? -1 : 1, ctrl, shift);
        else if (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END)
            on.ink.put(key == GLFW.GLFW_KEY_HOME ? 0 : on.ink.text.length(), shift);
        else if (key == GLFW.GLFW_KEY_BACKSPACE && on.ink.text.isEmpty()) {
            int i = on.flow.rows.indexOf(on.flow.of(on.picked));
            on.remove();
            if (i > 0) on.write(on.flow.rows.get(Math.min(i, on.flow.rows.size()) - 1).row(), -1);
        } else if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE && !on.ink.text.isEmpty() && on.act < 0)
            on.typed(() -> on.ink.erase(key == GLFW.GLFW_KEY_BACKSPACE ? -1 : 1, ctrl));
        else if (key == GLFW.GLFW_KEY_ESCAPE) on.ink = null;
        else return false;
        return true;
    }
}
