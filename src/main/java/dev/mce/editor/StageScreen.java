package dev.mce.editor;

import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** What the editors of animations and of scenes have in common: a document behind and panels to hide. */
abstract class StageScreen extends Screen implements Veil.Of {
    protected final DocumentScreen doc;
    protected final EditorSession session;
    protected final DocTree tree;
    protected final History history;
    protected final Saver saver;
    protected final Veil veil = new Veil();
    protected String message = "";

    StageScreen(DocumentScreen doc, EditorSession session, DocTree tree, String locale) {
        super(doc.getTitle());
        this.doc = doc;
        this.session = session;
        this.tree = tree;
        history = tree.history;
        saver = new Saver(session, tree, locale);
    }

    void save() {
        message = saver.save();
    }

    /** What comes after it in the story. */
    void next() {
        WhatNext.show(this, session, saver, tree, Minecraft.getInstance().options.languageCode);
    }

    /** Plays it in the world as the player will see it. */
    void test() {
        message = saver.test();
    }

    /** The same from a moment on. */
    void test(int from) {
        message = saver.test(from > 0 ? "" + from : "");
    }

    /** The answer to what was done, in the left lower corner of the picture. */
    void tell(String what) {
        message = what;
    }

    static void told(GuiGraphics g, Font font, String message, int y) {
        if (message.isEmpty()) return;
        String shown = Ui.fit(font, message, g.guiWidth() - KeyPanel.WIDTH - 40);
        Ui.panel(g, 6, y, 16 + font.width(shown), y + 14);
        g.drawString(font, shown, 11, y + 3, message.startsWith("!") ? Ui.red() : Ui.text());
    }

    /** A line in a small panel at a place. */
    static void told(GuiGraphics g, Font font, String text, int x, int y) {
        String shown = Ui.fit(font, text, g.guiWidth() - x - 20);
        Ui.panel(g, x, y, x + 10 + font.width(shown), y + 15);
        g.drawString(font, shown, x + 5, y + 4, text.startsWith("!") ? Ui.red() : Ui.text());
    }

    @Override
    public Veil veil() {
        return veil;
    }

    @Override
    public void onClose() {
        if (doc.direct) saver.leave(this, doc::onClose);
        else minecraft.setScreen(doc);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
