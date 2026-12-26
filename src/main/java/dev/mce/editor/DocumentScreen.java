package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * One story document as a form (D53). Ctrl+S saves; the server checks the whole story and marks the
 * lines with problems in red.
 */
final class DocumentScreen extends Screen {
    private final Screen back;
    private final EditorSession session;
    final DocTree tree;
    private final String locale;
    private final Saver saver;
    private final NpcLook look;
    private final FaceSwitches moves;
    private FormView form;
    private UiButton skin, face, move;
    private String wanted;
    private String message = "";

    DocumentScreen(Screen back, EditorSession session, DocTree tree, String locale) {
        super(Kinds.title(tree, session.known));
        this.back = back;
        this.session = session;
        this.tree = tree;
        tree.known = session.known;
        this.locale = locale;
        this.saver = new Saver(session, tree, locale);
        this.look = new NpcLook(session, tree);
        this.moves = new FaceSwitches(tree);
        session.story = tree.ns;
        tree.history.clear(); // what a template is made of is no change
    }

    @Override
    protected void init() {
        session.listen(
                l -> form.values.forget(),
                d -> Opened.show(this, session, d),
                r -> message = r.has("skin") || r.has("model") ? look.arrived(r) : saver.result(r));
        if (form == null) form = new FormView(font, session, tree, this::follow, this::part);
        form.spots.saves = this::save;
        form.values.forget(); // back from a document that may have got a name
        form.shows.file = () -> look.ask(told -> message = told);
        skin = button("mce.person.open", width - 8 - NpcLook.WIDTH, height - 71, NpcLook.WIDTH, 16, () -> {
            form.enter();
            PersonScreen.ask(session, tree, false, () -> {});
        });
        skin.icon(Icon.NPC);
        face = button("mce.editor.face.open", width - 8 - NpcLook.WIDTH, height - 53, NpcLook.WIDTH, 16, () -> {
            form.enter();
            minecraft.setScreen(new FaceScreen(this, session, tree, locale));
        });
        move = button("mce.editor.face.open", width - 8 - NpcLook.WIDTH, height - 53, NpcLook.WIDTH, 16, look::next);
        move.icon(Icon.PLAY);
        arrange();
        if (wanted != null) form.reveal(wanted, false);
        else if (tree.begun != null) form.reveal(tree.begun, true);
        tree.begun = null;
        wanted = null;
        int right = width - 10;
        button("mce.editor.save", right - 204, height - 24, 66, 18, this::save).icon(Icon.SAVE);
        button("mce.editor.test", right - 136, height - 24, 66, 18, () -> {
                    form.enter();
                    message = saver.test();
                })
                .icon(Icon.PLAY);
        button("gui.back", right - 68, height - 24, 66, 18, this::leave).icon(Icon.BACK);
        if (tree.doc.has("anchor") && !tree.kind.equals("trigger")) { // an event is put on its block in the form
            button("mce.editor.anchor_here", right - 324, height - 24, 116, 18, () -> {
                        form.enter();
                        session.request(
                                "anchor", tree.kind, tree.doc.get("anchor").getAsString());
                    })
                    .icon(Icon.REACH);
        }
        boolean scene = tree.kind.equals("scene"), talk = tree.kind.equals("dialogue");
        boolean effect = tree.kind.equals("effect");
        if (scene && !Standing.is(tree))
            button("mce.editor.standing", 124, 22, 150, 14, () -> {
                        form.enter();
                        String place = Standing.make(tree);
                        // a scene that has a place already stays there
                        if (!session.known.has("anchor", place)) session.request("anchor", tree.kind, place);
                        form = null;
                        rebuildWidgets();
                    })
                    .icon(Icon.REACH);
        if (!Chain.after(tree.kind).isEmpty())
            button("mce.editor.next", right - 290, height - 24, 82, 18, () -> {
                        form.enter();
                        WhatNext.show(this, session, saver, tree, locale);
                    })
                    .icon(Icon.REACH);
        if (scene || talk || effect || tree.kind.equals("animation")) {
            String name = scene
                    ? "mce.editor.timeline"
                    : talk ? "mce.editor.talk" : effect ? "mce.editor.effects" : "mce.editor.poses";
            button(name, 10, 22, 110, 14, () -> {
                        form.enter();
                        minecraft.setScreen(
                                scene
                                        ? new TimelineScreen(this, session, tree, locale)
                                        : talk
                                                ? new TalkScreen(this, session, tree, locale, false)
                                                : effect
                                                        ? new EffectScreen(this, session, tree, locale)
                                                        : new PoseScreen(this, session, tree, locale));
                    })
                    .icon(scene ? Icon.SCENE : talk ? Icon.TALK : effect ? Icon.EFFECT : Icon.ANIMATION);
        }
    }

    private UiButton button(String text, int x, int y, int w, int h, Runnable does) {
        return addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, h, does));
    }

    /** The figure of a character takes the right side while there is one. */
    private void arrange() {
        boolean shown = skin.visible = look.shown();
        face.visible = shown && look.person();
        move.visible = shown && !look.person();
        if (move.visible) move.setMessage(Component.literal(look.playing()));
        form.place(8, 40, width - 8 - (shown ? NpcLook.WIDTH + 4 : 0), height - 37);
        look.layout(width - 8 - NpcLook.WIDTH, 40, width - 8, bottom());
        moves.layout(width - 8 - NpcLook.WIDTH, height - 90, NpcLook.WIDTH);
    }

    /** Where the figure ends: a person has the switches of the face below. */
    private int bottom() {
        return height - (face.visible ? 94 : 75);
    }

    /** A picture or a model pulled into the window becomes the look of this character. */
    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> files) {
        if (SoundPick.is(files)) message = SoundPick.bring(session, files, id -> {});
        if (!tree.kind.equals("npc") || files.isEmpty() || SoundPick.is(files)) return;
        form.enter();
        message = look.take(files);
    }

    private void part(String path) {
        minecraft.setScreen(PartScreen.of(this, session, tree, locale, path, form));
    }

    /** Shows one line, unfolding what it is in. */
    void reveal(String path) {
        wanted = path;
    }

    /** An editor of its own was opened first, so leaving that one leaves this too. */
    boolean direct;

    /** Opens the document a line points to; one that does not exist yet starts from a template. */
    void follow(Suggest.Link to) {
        if (to.kind().equals("animation") && session.known.has("move", to.id())) {
            message = Component.translatable("mce.editor.model.own_move").getString();
            return;
        }
        if (session.known.has(to.kind(), to.id())) session.request("open", to.kind(), to.id());
        else Opened.show(net.minecraft.client.Minecraft.getInstance().screen, session, Offers.begun(tree, to), locale);
    }

    private void save() {
        form.enter();
        message = saver.save();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (form.key(key, scan, mods)) return true;
        if (key == GLFW.GLFW_KEY_S && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            save();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            leave();
            return true;
        }
        return tree.history.key(tree, key, mods) || super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return form.type(c, mods) || super.charTyped(c, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (form.click(mx, my)) return true;
        if (face.visible && moves.click(mx, my)) return true;
        return super.mouseClicked(mx, my, button) || look.press(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return look.drag(dx, dy) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        look.release();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return look.zoom(mx, my, dy) || form.scroll(mx, my, dy);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        arrange();
        super.render(g, mx, my, partial);
        if (skin.visible) look.render(g, font, width - 8 - NpcLook.WIDTH, bottom(), form.hot);
        if (face.visible) moves.render(g, font, mx, my);
        dev.mce.client.ui.Deco.title(g, font, Kinds.title(tree, session.known).getString() + (tree.dirty ? " *" : ""), 10, 9);
        form.render(g, mx, my, partial);
        String error = form.trouble(mx, my), told = error != null ? "! " + error : message;
        int room = width - (tree.doc.has("anchor") && !tree.kind.equals("trigger") ? 350 : 230);
        int y = height - 18;
        for (var row : Ui.rows(font, told, room).stream().limit(2).toList()) {
            g.drawString(font, row, 10, y, told.startsWith("!") ? Ui.red() : Ui.gold());
            y += 9;
        }
        form.renderBox(g, mx, my);
    }

    private void leave() {
        form.enter();
        saver.leave(this, this::onClose);
    }

    @Override
    public void onClose() {
        session.request("close", "", tree.ns);
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
