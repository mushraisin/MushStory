package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

/**
 * Changes a movement or an effect right from where it is used (D138). One of this story just opens; a ready one, or one
 * of another story, is copied into this story first, and the copy takes its place here, so nothing else changes.
 */
final class OwnCopy {
    static final Set<String> KINDS = Set.of("animation", "effect");

    private OwnCopy() {}

    /** The line "change it" under a field that names a movement or an effect. */
    static boolean offered(DocTree tree, DocTree.Row r) {
        return r.value().isJsonPrimitive()
                && KINDS.contains(Suggest.source(tree, r))
                && r.value().getAsString().contains(":");
    }

    /**
     * @param use puts the id of the copy where the ready one was
     * @return what to tell the author when it cannot be changed here, or an empty text
     */
    static String open(EditorSession session, DocTree tree, String kind, String id, Consumer<String> use) {
        if (kind.equals("animation") && session.known.has("move", id)) return I18n.get("mce.editor.model.own_move");
        if (!session.known.has(kind, id)) return "";
        Screen back = Minecraft.getInstance().screen;
        session.listen(l -> {}, d -> arrived(back, session, tree, d, use), r -> {});
        session.request("open", kind, id);
        return "";
    }

    /** A line of a form is followed: a movement or an effect opens as one of this story, the rest as it is. */
    static void follow(
            EditorSession session, DocTree tree, Suggest.Link to, Consumer<Suggest.Link> rest, Consumer<String> use) {
        boolean ours = KINDS.contains(to.kind())
                && session.known.has(to.kind(), to.id())
                && !session.known.has("move", to.id());
        if (ours) open(session, tree, to.kind(), to.id(), use);
        else rest.accept(to);
    }

    private static void arrived(Screen back, EditorSession session, DocTree tree, JsonObject d, Consumer<String> use) {
        DocTree from = DocTree.from(d);
        String locale = d.get("locale").getAsString();
        if (from.ns.equals(tree.ns)) {
            Opened.show(back, session, from, locale);
            return;
        }
        String path = from.id.substring(from.id.indexOf(':') + 1);
        DocTree own = Likeness.of(from, NameCard.id(path, tree.ns, session.known), Map.of(), Map.of(), true);
        own.call(I18n.get("mce.editor.own.name", session.known.called(from.kind, from.id)));
        use.accept(own.id);
        Opened.show(back, session, own, locale);
        new Saver(session, own, locale).save(); // the place that uses it never points to nothing
    }
}
