package dev.mce.editor;

import org.lwjgl.glfw.GLFW;

/** What keys and the mouse do in the editor of a scene (D184): who of its parts gets them, in which order. */
final class CutInput {
    private final TimelineScreen s;

    CutInput(TimelineScreen s) {
        this.s = s;
    }

    /** @return false: the window itself may have it */
    boolean key(int code, int scan, int mods) {
        if (s.right.key(code)) return true;
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0, save = ctrl && code == GLFW.GLFW_KEY_S;
        boolean poses = s.posing();
        if (poses && !s.running && !s.box.visible() && s.picture.joints.key(s, code, mods, s.session)) return true;
        if (s.menu.key(code) || s.box.key(code) || s.steps.key(code, scan, mods)) return true;
        if (s.picture.filming.on() && (code == GLFW.GLFW_KEY_SPACE || code == GLFW.GLFW_KEY_ESCAPE)) {
            s.picture.filming.stop();
            return true;
        }
        if (s.words.typed() && code == GLFW.GLFW_KEY_ESCAPE) { // only out of the field
            s.setFocused(null);
            return true;
        }
        if (s.words.typed()) {
            boolean done = code == GLFW.GLFW_KEY_ENTER;
            if (done) s.setFocused(null);
            if (save) s.save();
            return done; // not a new line
        }
        if (poses) {
            if (code == GLFW.GLFW_KEY_ESCAPE && !s.veil.back(code)) s.acts.posed();
            else if (save) s.save();
            else if (code == GLFW.GLFW_KEY_SPACE) s.togglePlay();
            else return s.veil.key(code, mods);
            return true;
        }
        if (s.picture.key(code) || s.veil.back(code) || s.veil.key(code, mods)) return true;
        if (code == GLFW.GLFW_KEY_ESCAPE && !(s.picks.empty() && s.view.picked.isEmpty())) {
            s.unpick();
            return true;
        }
        if (!ctrl && !s.steps.on() && s.eye().press(code)) return true;
        return s.keys.press(code, mods);
    }

    /** Lists and marks that lie over everything. */
    boolean lists(double mx, double my) {
        if (s.right.click(mx, my)) return true;
        boolean chosen = s.menu.click(mx, my) || s.box.click(mx, my);
        if (!chosen) s.box.near(mx, my);
        return chosen
                || s.steps.view.click(mx, my)
                || s.veil.click(mx, my)
                || !s.veil.handles()
                || s.told.click(mx, my);
    }

    /** Past all buttons: on the scale or on the picture. */
    boolean click(double mx, double my, int button) {
        s.setFocused(null);
        if (s.posing()) return s.picture.joints.grab(s, mx, my, button);
        if (!s.veil.open() || my < s.view.top() - 2 || s.steps.on())
            return s.picture.grab(s, mx, my, button, s.veil.open());
        s.told.none();
        return s.drag.click(mx, my, button);
    }

    boolean drag(double mx, double my) {
        if (s.posing()) return s.picture.joints.drag(mx, my);
        if (!s.drag.busy()) return s.picture.drag(s, mx, my);
        s.drag.drag(mx, my);
        return true;
    }

    void release() {
        if (s.drag.busy()) s.drag.release();
        else s.picture.release();
    }

    boolean scroll(double mx, double my, double dy) {
        int by = -(int) Math.signum(dy);
        if (s.menu.scroll(by) || s.steps.view.scroll(mx, my, by)) return true;
        if (s.box.inside(mx, my)) return s.box.scroll(mx, my, by * 3);
        if (s.posing()) return s.picture.joints.scroll(mx, my, dy);
        if (!s.veil.open() || my < s.view.top()) return s.picture.scroll(mx, my, dy);
        s.view.wheel(mx, dy);
        return true;
    }
}
