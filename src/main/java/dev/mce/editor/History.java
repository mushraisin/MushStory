package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.glfw.GLFW;

/**
 * The last states of a document with its words, for undo (D21). One for all windows a document is open
 * in (D40): what was done on the time scale can be taken back in the plain list of fields.
 */
final class History {
    private static final int SIZE = 100;

    private record State(JsonObject doc, Map<String, String> text) {
        static State of(DocTree tree) {
            return new State(tree.doc.deepCopy(), new HashMap<>(tree.text));
        }

        boolean is(DocTree tree) {
            return doc.equals(tree.doc) && text.equals(tree.text);
        }
    }

    private final Deque<State> past = new ArrayDeque<>(), undone = new ArrayDeque<>();

    /** Call before a change; calling it twice for one change does no harm. */
    void remember(DocTree tree) {
        tree.dirty = true;
        undone.clear();
        if (!past.isEmpty() && past.peek().is(tree)) return;
        past.push(State.of(tree));
        if (past.size() > SIZE) past.removeLast();
    }

    /** Puts the state before the last change back into the same document. */
    boolean undo(DocTree tree) {
        return step(tree, past, undone);
    }

    /** Takes the last undo back. */
    boolean redo(DocTree tree) {
        return step(tree, undone, past);
    }

    /** Ctrl+Z, Ctrl+Y and Ctrl+Shift+Z; true if the document is another one now. */
    boolean key(DocTree tree, int key, int mods) {
        if ((mods & GLFW.GLFW_MOD_CONTROL) == 0) return false;
        boolean back = key == GLFW.GLFW_KEY_Z && (mods & GLFW.GLFW_MOD_SHIFT) == 0;
        if (back) return undo(tree);
        return (key == GLFW.GLFW_KEY_Y || key == GLFW.GLFW_KEY_Z) && redo(tree);
    }

    void clear() {
        past.clear();
        undone.clear();
    }

    private static boolean step(DocTree tree, Deque<State> from, Deque<State> to) {
        while (!from.isEmpty() && from.peek().is(tree)) from.pop(); // remembered, but nothing came of it
        if (from.isEmpty()) return false;
        to.push(State.of(tree));
        State old = from.pop();
        List.copyOf(tree.doc.keySet()).forEach(tree.doc::remove);
        old.doc.entrySet().forEach(e -> tree.doc.add(e.getKey(), e.getValue()));
        old.text.forEach((key, words) -> {
            if (!words.equals(tree.text.put(key, words))) tree.changedText.add(key);
        });
        tree.errors.clear();
        tree.dirty = true;
        return true;
    }
}
