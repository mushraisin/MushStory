package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.glfw.GLFW;

/** What the keys do in a {@link FormView}, the wheel on a number, and the search among its lines. */
final class FormKeys {
    private final FormView on;

    FormKeys(FormView on) {
        this.on = on;
    }

    boolean key(int code, int scan, int mods) {
        if (on.field == null) return keys(code, mods);
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0, shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        boolean enter = code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER;
        if (code == GLFW.GLFW_KEY_ESCAPE) {
            on.stop();
        } else if (code == GLFW.GLFW_KEY_TAB) {
            String from = on.typing.row().path();
            on.enter();
            if (shift) previous(from);
            else next(from);
        } else if (enter && !shift) {
            String from = on.typing.row().path();
            on.enter();
            next(from);
        } else if (ctrl && code == GLFW.GLFW_KEY_S) {
            on.enter();
            return false; // the screen saves
        } else if (ctrl && code == GLFW.GLFW_KEY_Z) {
            on.stop(); // first the typing goes back
        } else {
            on.field.keyPressed(code, scan, mods);
        }
        return true;
    }

    /** Tab goes on to the next line that is written, not picked. */
    private void next(String from) {
        on.layout();
        String to = Form.after(on.lines, from, r -> on.edits.values(on.session, r).isEmpty());
        if (to != null) on.reveal(to, true);
    }

    /** Shift+Tab goes back to the line before it that is written. */
    private void previous(String from) {
        on.layout();
        String to = Form.before(on.lines, from, r -> on.edits.values(on.session, r).isEmpty());
        if (to != null) on.reveal(to, true);
    }

    /** Keys of the list itself: scroll it, copy a part, remove the line under the mouse. */
    private boolean keys(int code, int mods) {
        if (on.box.visible()) return on.box.key(code);
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        if (ctrl && code == GLFW.GLFW_KEY_D) {
            Form.Line l = on.under();
            if (l != null && l.sort() == Form.Sort.PIECE) {
                on.copy(l);
                return true;
            }
            return false;
        }
        if (code == GLFW.GLFW_KEY_DELETE) {
            Form.Line l = on.under();
            if (l == null || !l.extra()) return false;
            if (l.sort() == Form.Sort.SPOT) on.spots.clear(l.row());
            else on.edits.remove(l.row());
            return true;
        }
        int page = Math.max(FormView.ROW * 3, on.room() - 2 * FormView.ROW);
        return switch (code) {
            case GLFW.GLFW_KEY_PAGE_UP -> on.scrollBy(-page);
            case GLFW.GLFW_KEY_PAGE_DOWN -> on.scrollBy(page);
            case GLFW.GLFW_KEY_HOME -> on.scrollBy(-on.height);
            case GLFW.GLFW_KEY_END -> on.scrollBy(on.height);
            default -> false;
        };
    }

    /** Finds a field or a part by its name or value: the chosen line is shown, unfolding what it is in. */
    void find() {
        on.enter();
        var folded = new java.util.HashSet<>(on.tree.collapsed);
        on.tree.collapsed.clear();
        on.layout();
        List<Suggest.Option> all = new ArrayList<>();
        for (Form.Line l : on.lines) {
            if (l.sort() != Form.Sort.FIELD
                    && l.sort() != Form.Sort.HEAD
                    && l.sort() != Form.Sort.PIECE
                    && l.sort() != Form.Sort.IF
                    && l.sort() != Form.Sort.NOT
                    && l.sort() != Form.Sort.ANY
                    && l.sort() != Form.Sort.KIND
                    && l.sort() != Form.Sort.SPOT
                    && l.sort() != Form.Sort.STANDS
                    && l.sort() != Form.Sort.OFFER) continue;
            String value = on.paint.shown(l);
            all.add(new Suggest.Option(l.row().path(), l.label() + (value.isBlank() ? "" : " - " + value)));
        }
        on.tree.collapsed.addAll(folded);
        on.box.near(on.left + 60, on.top + 24);
        on.box.open(all, o -> on.reveal(o.value(), false));
    }

    /** Shift+wheel on a number: whole ones by 1, others by 0.1, seconds by half, hours by a quarter. */
    static boolean nudge(DocTree tree, Form.Line l, int dir) {
        if (l == null || l.sort() != Form.Sort.FIELD || Form.flag(l)) return false;
        DocTree.Row r = l.row();
        JsonElement v = r.value();
        if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) return false;
        String raw = v.getAsString();
        double now = v.getAsDouble(), next;
        boolean whole = !raw.contains(".") && !raw.contains("e") && !raw.contains("E"),
                seconds = FormValues.seconds(r),
                hour = FormValues.hour(r);
        if (seconds) next = Math.max(0, Math.round(now) + dir * 10);
        else if (hour) next = Math.clamp(Math.round(now * 4) / 4.0 + dir * 0.25, 0, 24);
        else if (whole) next = (long) now + dir;
        else next = Math.round((now + dir * 0.1) * 100) / 100.0;
        if (next == now) return true;
        if (seconds || whole && !hour) tree.replace(r, new JsonPrimitive((long) next));
        else tree.replace(r, new JsonPrimitive(next));
        return true;
    }
}
