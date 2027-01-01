package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/** Changes the story on its map (D137): makes what comes next and ties it to what is there, one save after another. */
final class ChainMaker {
    private final EditorSession session;
    private final String locale;
    private final Deque<Runnable> left = new ArrayDeque<>();
    private Consumer<DocTree> onDoc = t -> {};
    /** The part of the map to look at in the end. */
    final String node;

    private ChainMaker(EditorSession session, String locale, String kind, String id) {
        this.session = session;
        this.locale = locale;
        node = kind + " " + id;
    }

    /** @param from what it comes after, or null */
    static ChainMaker next(EditorSession session, String locale, StoryGraph.Box from, DocTree made) {
        ChainMaker m = new ChainMaker(session, locale, made.kind, made.id);
        if (from != null && Chain.waits(from.kind(), made.kind)) made.doc.add("require", Chain.condition(from.id()));
        m.left.add(() -> m.save(made));
        if (from != null && !Chain.waits(from.kind(), made.kind)) m.tie(from, made.kind, made.id);
        return m;
    }

    /** A new event begins what is there already. */
    static ChainMaker begin(EditorSession session, String locale, StoryGraph.Box what, DocTree event) {
        ChainMaker m = new ChainMaker(session, locale, event.kind, event.id);
        empty(event);
        Chain.link(event.kind, event.doc, what.kind(), what.id());
        m.left.add(() -> m.save(event));
        return m;
    }

    /** What is there already comes after {@code from}. */
    static ChainMaker tie(EditorSession session, String locale, StoryGraph.Box from, StoryGraph.Box to) {
        ChainMaker m = new ChainMaker(session, locale, to.kind(), to.id());
        if (Chain.waits(from.kind(), to.kind()))
            m.change(to.kind(), to.id(), t -> t.doc.add("require", Chain.condition(from.id())));
        else m.tie(from, to.kind(), to.id());
        return m;
    }

    static ChainMaker rename(EditorSession session, String locale, StoryGraph.Box what, String name) {
        ChainMaker m = new ChainMaker(session, locale, what.kind(), what.id());
        m.change(what.kind(), what.id(), t -> t.call(name));
        return m;
    }

    /** After {@code from} the player goes to another place (D231). */
    static ChainMaker travel(EditorSession session, String locale, StoryGraph.Box from, String place) {
        ChainMaker m = new ChainMaker(session, locale, from.kind(), from.id());
        m.change(from.kind(), from.id(), t -> {
            if (from.kind().equals("trigger")) empty(t);
            JsonObject go = new JsonObject();
            go.addProperty("type", "skip");
            go.addProperty("anchor", place);
            Chain.does(from.kind(), t.doc, go);
        });
        return m;
    }

    /** The scene plays in another place, and those who saw it stay there. */
    static ChainMaker move(EditorSession session, String locale, StoryGraph.Box scene, String place) {
        ChainMaker m = new ChainMaker(session, locale, scene.kind(), scene.id());
        m.change(scene.kind(), scene.id(), t -> put(session, t, place));
        return m;
    }

    /** A location or a mark is used as it is; in a world the scene gets a place of its own that can be moved. */
    static void put(EditorSession session, DocTree scene, String place) {
        String at = place;
        if (place.startsWith("world_")) {
            at = scene.id.substring(scene.id.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_");
            session.request("anchor", "=" + place, at);
        }
        session.fresh = scene.id;
        scene.doc.addProperty("anchor", at);
        scene.doc.addProperty("stays", true);
    }

    private void tie(StoryGraph.Box from, String kind, String id) {
        change(from.kind(), from.id(), t -> {
            if (from.kind().equals("trigger")) empty(t);
            Chain.link(from.kind(), t.doc, kind, id);
        });
    }

    /** The words a new event says only so that it is not empty are not needed any more. */
    private static void empty(DocTree t) {
        JsonArray all = t.doc.getAsJsonArray("actions");
        if (all.size() != 1
                || !all.get(0).getAsJsonObject().get("type").getAsString().equals("message")) return;
        String key = all.get(0).getAsJsonObject().get("text").getAsString();
        if (I18n.get("mce.editor.first.place").equals(t.text.get(key))) all.remove(0);
    }

    private void change(String kind, String id, Consumer<DocTree> how) {
        left.add(() -> {
            onDoc = t -> {
                how.accept(t);
                save(t);
            };
            session.request("open", kind, id);
        });
    }

    private void save(DocTree t) {
        session.save(t.kind, t.id, t.doc, t.textPayload(locale));
    }

    /** @return false when all is done */
    boolean go() {
        Runnable r = left.poll();
        if (r != null) r.run();
        return r != null;
    }

    void document(JsonObject answer) {
        onDoc.accept(DocTree.from(answer));
    }
}
