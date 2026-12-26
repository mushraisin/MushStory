package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * Everything around the body in both pose editors (D45): the tree of bones, the exact numbers and the
 * keys, with what the mouse and the keyboard do there.
 */
final class RigBoard {
    interface Host extends Rig.Host, DopeSheet.Host {
        DocTree tree();
    }

    private final Host host;
    private final IntSupplier time;
    final Rig rig;
    final DopeSheet sheet;
    private final BoneTree bones = new BoneTree();
    private final Numbers numbers;
    private final TieList ties;
    private Part shown;
    private boolean held; // the time scale is

    RigBoard(Host host, IntSupplier time) {
        this.host = host;
        this.time = time;
        rig = new Rig(host);
        sheet = new DopeSheet(host);
        numbers = new Numbers(rig, host);
        ties = new TieList(rig, host.ties());
    }

    void layout(int width, int height, int top, boolean open) {
        layout(width, height, top, open, 0);
    }

    /**
     * Without {@code open} the panels take no room and no clicks.
     *
     * @param under how much of the time scale is left for another row
     */
    void layout(int width, int height, int top, boolean open, int under) {
        int bottom = height - 26 - under, scale = open ? sheetTop(height) : height;
        bones.layout(top, open ? scale - 4 : top);
        numbers.layout(width, top, open);
        ties.layout(width, numbers.bottom() + 4, open);
        sheet.layout(width, scale, open ? bottom : height);
        if (rig.part != shown) bones.show(rig.part);
        shown = rig.part;
    }

    static int sheetTop(int height) {
        return height - 27 - Math.max(56, Math.min(140, height * 27 / 100));
    }

    boolean over(double mx, double my) {
        return bones.over(mx, my) || numbers.over(mx, my) || ties.over(mx, my) || sheet.over(my);
    }

    /** True when the click was for the panels. */
    boolean click(double mx, double my, int button) {
        if (numbers.typing() || numbers.over(mx, my)) numbers.click(mx, my, button);
        ties.click(mx, my);
        if (sheet.over(my)) {
            held = true;
            sheet.click(mx, my, button);
        } else if (bones.at(mx, my) != null) {
            rig.part = bones.at(mx, my);
        }
        return over(mx, my);
    }

    boolean drag(double mx, double my) {
        if (numbers.busy()) {
            numbers.drag(mx, my);
            return true;
        }
        return held && sheet.drag(mx, my);
    }

    void release() {
        held = false;
        rig.release();
        numbers.release();
        sheet.release();
    }

    boolean scroll(double mx, double my, int way) {
        if (way == 0 || numbers.scroll(mx, my, way)) return true;
        if (sheet.over(my)) sheet.scroll(mx, way);
        else if (bones.over(mx, my)) bones.scroll(-way * 2);
        return over(mx, my);
    }

    boolean type(char c) {
        return numbers.type(c);
    }

    /** A number is being typed. */
    boolean typing(int code) {
        return numbers.key(code);
    }

    /** Keys that mean the same in both editors. */
    boolean key(int code, int mods, EditorSession session) {
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        switch (code) {
            case GLFW.GLFW_KEY_UP -> rig.cycle(-1);
            case GLFW.GLFW_KEY_DOWN -> rig.cycle(1);
            case GLFW.GLFW_KEY_DELETE -> sheet.remove(time.getAsInt());
            case GLFW.GLFW_KEY_C -> {
                if (ctrl) session.bones = BoneKeys.copy(host.keys(), sheet.chosen(time.getAsInt()));
            }
            case GLFW.GLFW_KEY_V -> {
                if (ctrl && session.bones != null) sheet.paste(session.bones, time.getAsInt());
            }
            case GLFW.GLFW_KEY_A -> {
                if (ctrl) sheet.all();
            }
            case GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_Y -> {
                sheet.picked.clear();
                if (host.tree().history.key(host.tree(), code, mods)) host.undone();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** {@code now} is the key at the time mark, or null. */
    void render(GuiGraphics g, Font font, JsonObject now, double mark, double mx, double my) {
        bones.render(g, font, rig.part, p -> now != null && PoseKeys.has(now, p.id()), mx, my);
        numbers.render(g, font, mx, my);
        ties.render(g, font, mx, my);
        sheet.render(g, font, rig.part, mark, mx, my);
    }
}
