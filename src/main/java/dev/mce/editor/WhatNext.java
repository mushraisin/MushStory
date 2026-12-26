package dev.mce.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** What comes after a document: it is saved, and the map shows what can be made behind it (D215). */
final class WhatNext {
    private WhatNext() {}

    static void show(Screen from, EditorSession session, Saver saver, DocTree tree, String locale) {
        Runnable go = () -> {
            StoryScreen s = new StoryScreen(from, session, locale);
            session.story = tree.ns;
            s.picked = tree.kind + " " + tree.id;
            s.made = true;
            Minecraft.getInstance().setScreen(s);
        };
        if (tree.dirty) saver.leave(go);
        else go.run();
    }
}
