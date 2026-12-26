package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Ties a scene to a place in the world when the author first needs one (D21). */
final class ScenePlace {
    private final EditorSession session;
    private final DocTree tree;
    private final History history;
    private Runnable waiting;

    ScenePlace(EditorSession session, DocTree tree, History history) {
        this.session = session;
        this.tree = tree;
        this.history = history;
    }

    private String anchor() {
        return tree.doc.has("anchor") ? tree.doc.get("anchor").getAsString() : "";
    }

    Optional<AnchorFrame> now() {
        return session.known.place(anchor(), Minecraft.getInstance().level);
    }

    /**
     * Runs {@code then} once the scene has a place here, right away if it has one. Returns what is in
     * the way, or an empty text.
     */
    String need(Runnable then) {
        if (now().isPresent()) {
            then.run();
            return "";
        }
        String anchor = anchor();
        if (session.known.has("anchor", anchor)) {
            return Component.translatable("mce.editor.time.other_world", anchor).getString();
        }
        if (anchor.isEmpty()) {
            anchor = tree.id.substring(tree.id.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_");
            history.remember(tree);
            tree.doc.addProperty("anchor", anchor);
        }
        if (session.known.has("anchor", anchor)) return need(then); // the name is already a place in this world
        waiting = then;
        session.request("anchor", tree.kind, anchor);
        session.request("list", "", "");
        return "";
    }

    /** Lets the author mark a piece of the world for an action of the scene. */
    void mark(Screen screen, JsonObject of, Consumer<String> done) {
        session.box.start(screen, tree, of, done);
    }

    /** Lets the author walk a way for an action of the scene; returns what is in the way of it. */
    String walk(Screen screen, JsonObject of, Consumer<JsonArray> done) {
        return need(() -> {
            AnchorFrame from = of.has("anchor")
                    ? session.known
                            .place(of.get("anchor").getAsString(), Minecraft.getInstance().level)
                            .orElseGet(this::frame)
                    : frame();
            session.way.start(screen, from, done);
        });
    }

    /** A new list came from the server: the place asked for is known now. */
    boolean arrived() {
        if (waiting == null || now().isEmpty()) return false;
        Runnable then = waiting;
        waiting = null;
        then.run();
        return true;
    }

    /** Where the scene plays: its place in the world, or around the player like the game does. */
    AnchorFrame frame() {
        var p = Minecraft.getInstance().player;
        return now().orElseGet(() -> new AnchorFrame(p.getX(), p.getY(), p.getZ(), Math.round(p.getYRot())));
    }
}
