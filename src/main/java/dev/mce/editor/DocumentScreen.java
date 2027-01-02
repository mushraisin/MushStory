package dev.mce.editor;

import dev.mce.client.selftest.Told;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * One story document as a form (D53). Ctrl+S saves; the server checks the whole story and marks the
 * lines with problems in red.
 */
final class DocumentScreen extends Screen implements Side.On, TopBar.On, Told {
    private final Screen back;
    private final EditorSession session;
    final DocTree tree;
    private final String locale;
    private final Saver saver;
    private final NpcLook look;
    private final FaceSwitches moves;
    private FormView form;
    private UiButton skin, face, move, dress;
    private String wanted;
    private String message = "";
    private TopBar bar;
    /** A character has a place in a world, as the button says. */
    private boolean stood;
    /** Whether there is a second row of buttons, for what only this kind has. */
    private boolean more;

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
                l -> {
                    form.values.forget();
                    if (tree.kind.equals("npc") && stood != form.spots.stood() && !form.busy()) rebuildWidgets();
                },
                d -> Opened.show(this, session, d),
                r -> message = r.has("skin") || r.has("model") ? look.arrived(r) : saver.result(r));
        if (form == null) form = new FormView(font, session, tree, this::follow, this::part);
        form.spots.saves = this::save;
        form.values.forget(); // back from a document that may have got a name
        form.shows.file = () -> look.ask(told -> message = told);
        if (look.shown()) form.shows.dresser = (model, then) -> look.dress(model, then, told -> message = told);
        skin = button("mce.person.open", width - 8 - NpcLook.WIDTH, height - 50, NpcLook.WIDTH, 16, () -> {
            form.enter();
            PersonScreen.ask(session, tree, false, () -> {});
        });
        skin.icon(Icon.NPC);
        dress = button("mce.person.dress", width - 8 - NpcLook.WIDTH, height - 68, NpcLook.WIDTH, 16, () -> {
            form.enter();
            look.dress(null, null, told -> message = told);
        });
        dress.icon(Icon.PENCIL);
        face = button("mce.editor.face.open", width - 8 - NpcLook.WIDTH, height - 32, NpcLook.WIDTH, 16, () -> {
            form.enter();
            minecraft.setScreen(new FaceScreen(this, session, tree, locale));
        });
        move = button("mce.editor.face.open", width - 8 - NpcLook.WIDTH, height - 32, NpcLook.WIDTH, 16, look::next);
        move.icon(Icon.PLAY);
        arrange();
        if (wanted != null) form.reveal(wanted, false);
        else if (tree.begun != null) form.reveal(tree.begun, true);
        tree.begun = null;
        wanted = null;
        bar = new TopBar(this, left(), this::addRenderableWidget).back(this::leave);
        bar.usual(
                this::save,
                () -> {
                    form.enter();
                    message = saver.test();
                },
                Chain.after(tree.kind).isEmpty()
                        ? null
                        : () -> {
                            form.enter();
                            WhatNext.show(this, session, saver, tree, locale);
                        },
                tree,
                () -> form.values.forget());
        own();
    }

    private int left() {
        return session.side.left(width);
    }

    /** What only this kind of documents has. */
    private void own() {
        int x = left() + 6;
        more = false;
        boolean scene = tree.kind.equals("scene"), talk = tree.kind.equals("dialogue");
        boolean effect = tree.kind.equals("effect");
        if (scene || talk || effect || tree.kind.equals("animation")) {
            String name = scene
                    ? "mce.editor.timeline"
                    : talk ? "mce.editor.talk" : effect ? "mce.editor.effects" : "mce.editor.poses";
            x = row(name, x, scene ? Icon.SCENE : talk ? Icon.TALK : effect ? Icon.EFFECT : Icon.ANIMATION, () ->
                    minecraft.setScreen(
                            scene
                                    ? new TimelineScreen(this, session, tree, locale)
                                    : talk
                                            ? new TalkScreen(this, session, tree, locale, false)
                                            : effect
                                                    ? new EffectScreen(this, session, tree, locale)
                                                    : new PoseScreen(this, session, tree, locale)));
        }
        if (tree.kind.equals("npc")) {
            int at = x;
            stood = form.spots.stood();
            x = row(form.spots.stood() ? "mce.editor.stands.where" : "mce.editor.stands.into", x, Icon.WORLD, () -> form.stand(at, TopBar.TALL + 20));
        }
        if (Plan.has(tree.kind))
            x = row("mce.editor.studio", x, Icon.REACH, () -> minecraft.setScreen(new StudioScreen(this, session, tree, locale, null)));
        if (scene && !Standing.is(tree))
            x = row("mce.editor.standing", x, Icon.REACH, () -> {
                String place = Standing.make(tree);
                // a scene that has a place already stays there
                if (!session.known.has("anchor", place)) session.request("anchor", tree.kind, place);
                form = null;
                rebuildWidgets();
            });
        if (tree.doc.has("anchor") && !tree.kind.equals("trigger")) // an event is put on its block in the form
            row("mce.editor.anchor_here", x, Icon.REACH, () ->
                    session.request("anchor", tree.kind, tree.doc.get("anchor").getAsString()));
    }

    private int row(String name, int x, Icon icon, Runnable does) {
        more = true;
        int w = font.width(Component.translatable(name)) + Icon.SIZE + 13;
        button(name, x, TopBar.TALL + 3, w, 15, () -> {
                    form.enter();
                    does.run();
                })
                .icon(icon);
        return x + w + 3;
    }

    // --- the list at the side ---

    @Override
    public void go(Runnable then) {
        form.enter();
        saver.leave(this, () -> {
            closed();
            then.run();
        });
    }

    @Override
    public Optional<ScreenRectangle> told(String words) {
        return form.told(words);
    }

    void closed() {
        session.request("close", "", tree.ns);
    }

    @Override
    public String here() {
        return tree.kind.equals("project") ? "rules" : tree.kind + " " + tree.id;
    }

    private UiButton button(String text, int x, int y, int w, int h, Runnable does) {
        return addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, h, does));
    }

    /** The figure of a character takes the right side while there is one. */
    private void arrange() {
        boolean shown = skin.visible = look.shown();
        face.visible = dress.visible = shown && look.person();
        move.visible = shown && !look.person();
        if (move.visible) move.setMessage(Component.literal(look.playing()));
        form.place(left() + 6, top(), width - 8 - (shown ? NpcLook.WIDTH + 4 : 0), height - 16);
        look.layout(width - 8 - NpcLook.WIDTH, top(), width - 8, bottom());
        moves.layout(width - 8 - NpcLook.WIDTH, height - 87, NpcLook.WIDTH);
    }

    private int top() {
        return more ? TopBar.TALL + 22 : TopBar.TALL + 4;
    }

    /** Where the figure ends: a person has the switches of the face below. */
    private int bottom() {
        return height - (face.visible ? 91 : 54);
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
        else {
            DocTree made = Offers.begun(tree, to);
            made.arrived = saver::aside;
            Opened.show(net.minecraft.client.Minecraft.getInstance().screen, session, made, locale);
        }
    }

    private void save() {
        form.enter();
        message = saver.save();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_F && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            form.find();
            return true;
        }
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
        renderBackground(g, mx, my, partial);
        bar.render(g, Kinds.icon(tree.kind), Kinds.title(tree, session.known).getString(), tree.dirty);
        for (var r : renderables) r.render(g, mx, my, partial);
        if (skin.visible) look.render(g, font, width - 8 - NpcLook.WIDTH, bottom(), form.hot);
        if (face.visible) moves.render(g, font, mx, my);
        form.render(g, mx, my, partial);
        String error = form.trouble(mx, my), told = error != null ? "! " + error : message;
        g.drawString(
                font,
                Ui.fit(font, told, width - left() - 16),
                left() + 8,
                height - 12,
                told.startsWith("!") ? Ui.red() : Ui.gold());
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
