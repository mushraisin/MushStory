package dev.mce.editor;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Shows a document in the editor made for its kind. */
final class Opened {
    private Opened() {}

    /** The answer of the server to "open". */
    static void show(Screen back, EditorSession session, JsonObject answer) {
        show(back, session, DocTree.from(answer), answer.get("locale").getAsString());
    }

    /** Scenes open on their timeline, animations in the pose editor and dialogues as a script, with the plain document behind it. */
    static void show(Screen back, EditorSession session, DocTree tree, String locale) {
        Minecraft mc = Minecraft.getInstance();
        session.remember(tree.kind, tree.id);
        String begun = tree.begun;
        DocumentScreen doc = new DocumentScreen(back, session, tree, locale);
        doc.direct = true;
        mc.setScreen(doc);
        if (Plan.has(tree.kind) && !tree.kind.equals("npc")) // a character is written as a list, the world is a button away
            mc.setScreen(new StudioScreen(doc, session, tree, locale, begun));
        if (tree.kind.equals("animation")) mc.setScreen(new PoseScreen(doc, session, tree, locale));
        if (tree.kind.equals("scene")) {
            TimelineScreen line = new TimelineScreen(doc, session, tree, locale);
            mc.setScreen(line);
            if (session.now != null && session.now.scene().equals(tree.id)) line.seek(session.now.tick());
            session.now = null;
        }
        if (tree.kind.equals("effect")) mc.setScreen(new EffectScreen(doc, session, tree, locale));
        if (tree.kind.equals("dialogue")) mc.setScreen(new TalkScreen(doc, session, tree, locale, true));
    }
}
