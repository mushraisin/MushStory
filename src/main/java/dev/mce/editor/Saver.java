package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Saves the open document and runs it; what each step returns is the message for the window (D40). */
final class Saver {
    private final EditorSession session;
    private final DocTree tree;
    private final String locale;
    private String testing;
    /** Where it goes when the server has taken what was changed. */
    private Runnable leaving;
    /** What is on its way to the server, with its texts; null when nothing is. */
    private JsonObject sent, words;

    Saver(EditorSession session, DocTree tree, String locale) {
        this.session = session;
        this.tree = tree;
        this.locale = locale;
    }

    String save() {
        words = tree.textPayload(locale);
        sent = tree.doc.deepCopy();
        session.save(tree.kind, tree.id, tree.doc, words);
        return saving();
    }

    private static String saving() {
        return Component.translatable("mce.editor.saving").getString();
    }

    /** Whether something was changed after it was sent. */
    private boolean later() {
        return !sent.equals(tree.doc) || !words.equals(tree.textPayload(locale));
    }

    /** Those of the texts that are not on the server as they are now. */
    private Set<String> since(Set<String> keys, String language) {
        JsonObject there = words.has(language) ? words.getAsJsonObject(language) : new JsonObject();
        Set<String> out = new HashSet<>(keys);
        out.removeIf(k -> there.has(k) && there.get(k).getAsString().equals(tree.text.getOrDefault(k, "")));
        return out;
    }

    String test() {
        return test("");
    }

    /**
     * Steps back to the world and runs the document, after saving it if something changed.
     *
     * @param from the node a talk begins with or the moment of a scene, empty for its own beginning
     */
    String test(String from) {
        if (tree.dirty) {
            testing = from;
            return save();
        }
        session.tried |= tree.kind.equals("dialogue");
        session.request("play", tree.kind, tree.id + (from.isEmpty() ? "" : "#" + from));
        session.request("close", "", tree.ns);
        session.toWorld(Minecraft.getInstance().screen);
        return "";
    }

    /** Leaves the window, asking first about what is not saved. */
    void leave(Screen from, Runnable go) {
        if (sent != null && leaving == null && !later()) { // all of it is on its way: nothing to ask about
            leaving = go;
            session.tell(saving());
            return;
        }
        session.leave.ask(from, this, tree.dirty, go);
    }

    void leave(Runnable go) {
        leaving = go;
        session.tell(save());
    }

    /** A document that was opened from another one is there now, so the other one, which names it, can be saved too. */
    private void arrived() {
        Runnable then = tree.arrived;
        tree.arrived = () -> {};
        then.run();
    }

    /** Saves it while the author is already in another document. */
    void aside() {
        if (!tree.dirty) return;
        sent = tree.doc.deepCopy();
        session.aside(tree, words = tree.textPayload(locale), this::result);
    }

    /** The server answered a save. */
    String result(JsonObject r) {
        if (r.has("told")) return r.get("told").getAsString(); // about something else than the document
        String said = r.get("message").getAsString();
        if (said.startsWith("mce.editor.saved:") && !said.equals("mce.editor.saved:" + tree.id))
            return EditorText.result(r); // what was made beside it
        boolean later = sent != null && later();
        Set<String> texts = later ? since(tree.changedText, locale) : Set.of();
        Set<String> fresh = later ? since(tree.newKeys, "en_us") : Set.of();
        boolean saved = tree.applyResult(r);
        if (saved && later) {
            tree.dirty = true;
            tree.changedText.addAll(texts);
            tree.newKeys.addAll(fresh);
        }
        sent = words = null;
        if (saved) arrived();
        String from = testing;
        testing = null;
        Runnable go = leaving;
        leaving = null;
        session.request("list", "", ""); // suggestions learn the new ids, scenes the new places
        if (saved && from != null) test(from);
        if (saved && go != null) go.run();
        else if (saved && !later && from == null) session.leave.saved();
        return EditorText.result(r);
    }
}
