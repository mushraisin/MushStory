package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.dialogue.LetterSounds;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.Young;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Gender;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Man or woman, which body and which skin (D217): asked before a character is made, and changed here later. */
final class PersonScreen extends Screen {
    private static final int LEFT = 8, TOP = 26, GAP = 5, WIDEST = 92, ROW = 18;
    private static final String STAND = "mce:breathe", WAVE = "mce:wave";

    /** A body on a card; null is one's own model. */
    private record Body(Figure figure, int x0, int y0, int x1, int y1) {
        boolean over(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private final Screen back;
    private final EditorSession session;
    private final DocTree tree;
    private final Runnable then;
    private final boolean fresh;
    private final NpcLook look;
    private final WhoDoll moves = new WhoDoll();
    private final FigureView small = new FigureView();
    private SkinDoll doll;
    private List<Body> bodies = List.of();
    /** The look before a model of their own was put on, to come back to. */
    private JsonObject person;

    private UiButton skins, file, dressed;
    private String message = "";

    private PersonScreen(EditorSession session, DocTree tree, boolean fresh, Runnable then) {
        super(Component.translatable(fresh ? "mce.person.new" : "mce.person.title"));
        this.back = Minecraft.getInstance().screen;
        this.session = session;
        this.tree = tree;
        this.fresh = fresh;
        this.then = then;
        look = new NpcLook(session, tree);
    }

    /** @param fresh it is only being made: {@code then} makes it, "back" does not */
    static void ask(EditorSession session, DocTree tree, boolean fresh, Runnable then) {
        if (!fresh) tree.history.remember(tree);
        Minecraft.getInstance().setScreen(new PersonScreen(session, tree, fresh, then));
    }

    private boolean woman() {
        return Suggest.text(tree.doc, "gender").equals(Gender.FEMALE.id);
    }

    private JsonObject model() {
        return tree.doc.getAsJsonObject("model");
    }

    private Figure figure() {
        return Figure.named(Suggest.text(model(), "bust"));
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, r -> {
            message = r.has("skin") || r.has("model") ? look.arrived(r) : EditorText.result(r);
            if (minecraft.screen == this) rebuildWidgets();
        });
        doll = new SkinDoll(minecraft.player);
        small.init(doll);
        int right = width - NpcLook.WIDTH - 16, wide = right - LEFT;
        look.layout(right + 8, TOP, width - 8, height - 34);
        int apart = wide - 3 * GAP, y = TOP + 12;
        int half = Math.min(96, apart * 2 / 9), span = Math.min(130, (apart - 2 * half) / 2);
        gender(Gender.MALE, LEFT, y, half);
        gender(Gender.FEMALE, LEFT + half + GAP, y, half);
        List<Figure> all = new java.util.ArrayList<>(
                woman() && !Young.child(Suggest.text(model(), "skin")) ? List.of(Figure.SMALL, Figure.MEDIUM, Figure.LARGE, Figure.USUAL) : List.of(Figure.USUAL));
        all.add(null);
        int one = Math.min(WIDEST, (wide - GAP * (all.size() - 1)) / all.size());
        int top = y + ROW + 18, low = Math.min(top + 190, height - 72);
        bodies = new java.util.ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            int x = LEFT + i * (one + GAP);
            bodies.add(new Body(all.get(i), x, top, x + one, low));
        }
        skins = add("mce.person.skins", LEFT, low + 8, half, this::skins).icon(Icon.NPC);
        file = add("mce.person.file", LEFT + half + GAP, low + 8, half, this::file)
                .icon(Icon.PLUS);
        skins.active = look.person();
        dressed = add("mce.person.dress", LEFT, low + 8 + ROW + GAP, 2 * half + GAP, () -> dress(model())).icon(Icon.PENCIL);
        dressed.active = look.person();
        HeightSlider tall = new HeightSlider(LEFT + 2 * (half + GAP), y, span, ROW, model(), look.person());
        tall.setTooltip(Tooltip.create(Component.translatable("mce.person.height.hint")));
        addRenderableWidget(tall);
        SpeedSlider quick = new SpeedSlider(LEFT + 2 * half + span + 3 * GAP, y, span, ROW, tree.doc);
        quick.setTooltip(Tooltip.create(Component.translatable("mce.person.speed.hint")));
        addRenderableWidget(quick);
        int end = width - 8;
        add("gui.back", end - 66, height - 24, 66, this::onClose).icon(Icon.BACK).visible = fresh;
        UiButton make = add(
                fresh ? "mce.person.make" : "mce.person.done",
                fresh ? end - 170 : end - 100,
                height - 24,
                100,
                this::make);
        make.icon(Icon.CHECK).primary();
    }

    private UiButton add(String text, int x, int y, int w, Runnable does) {
        return addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, ROW, does));
    }

    private void gender(Gender g, int x, int y, int w) {
        UiButton b = add("mce.person." + g.id, x, y, w, () -> {
            put(g);
            LetterSounds.sample(g == Gender.FEMALE);
            rebuildWidgets();
        });
        b.picked(woman() == (g == Gender.FEMALE) && tree.doc.has("gender"));
        b.setTooltip(Tooltip.create(Component.translatable("mce.person.sound")));
    }

    /** A body and a skin of the game change with it, what the author has brought along stays. */
    private void put(Gender g) {
        boolean same = Suggest.text(tree.doc, "gender").equals(g.id);
        tree.doc.addProperty("gender", g.id);
        if (same || !look.person()) return;
        String now = Suggest.text(model(), "skin");
        if (now.isEmpty() || now.contains("/player/")) Newcomer.dress(model(), g, tree.name(), session);
        if (g == Gender.MALE) model().remove("bust");
        else if (!model().has("bust")) model().addProperty("bust", Figure.SMALL.id);
    }

    private void body(Figure f) {
        if (f == null) {
            if (look.person()) person = model().deepCopy();
            look.ask(told -> message = told);
            return;
        }
        if (!look.person()) {
            JsonObject again = person != null ? person : new JsonObject();
            again.addProperty("kind", "player");
            tree.doc.add("model", again);
            if (person == null) Newcomer.dress(again, woman() ? Gender.FEMALE : Gender.MALE, tree.name(), session);
        }
        if (f == Figure.USUAL) model().remove("bust");
        else model().addProperty("bust", f.id);
        rebuildWidgets();
    }

    private void skins() {
        SkinsScreen.ask(new SkinsScreen.Ask(
                model(),
                Suggest.text(model(), "skin"),
                session.known.of("skin"),
                (id, slim) -> skin(id, slim),
                this::file,
                this::dress));
    }

    private void dress(JsonObject with) {
        look.dress(with, this::skin, told -> message = told);
    }

    private void skin(String id, boolean slim) {
        model().addProperty("skin", id);
        if (slim) model().addProperty("slim", true);
        else model().remove("slim");
        OurSkins.suit(model(), id);
    }

    private void file() {
        if (look.person()) person = model().deepCopy();
        look.ask(told -> message = told);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty() || SoundPick.is(files)) return;
        if (look.person()) person = model().deepCopy();
        message = look.take(files);
    }

    private void make() {
        minecraft.setScreen(back);
        then.run();
    }

    @Override
    public void onClose() {
        if (fresh) minecraft.setScreen(back);
        else make();
    }

    // --- picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, Ui.fit(font, title.getString() + ": " + tree.name(), width - 20), 10, 9);
        g.drawString(font, I18n.get("mce.person.gender"), LEFT, TOP, Ui.soft());
        Body first = bodies.get(0);
        g.drawString(font, I18n.get("mce.person.model"), LEFT, first.y0 - 12, Ui.soft());
        for (Body b : bodies) card(g, b, b.over(mx, my));
        int x = width - 8 - NpcLook.WIDTH;
        Ui.panel(g, x, TOP, width - 8, height - 34);
        look.render(g, font, x, height - 34, null);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200); // before the figure
        for (var r : renderables) r.render(g, mx, my, partial);
        if (!message.isEmpty())
            g.drawString(
                    font,
                    Ui.fit(font, message.replaceFirst("^! ", ""), width - (fresh ? 190 : 120)),
                    LEFT,
                    height - 19,
                    message.startsWith("! ") ? Ui.red() : Ui.soft());
        g.pose().popPose();
    }

    private void card(GuiGraphics g, Body b, boolean lit) {
        boolean own = !look.person(), on = b.figure == null ? own : !own && figure() == b.figure;
        UiButton.face(g, b.x0, b.y0, b.x1, b.y1, true, lit, on, false, lit ? 1 : 0);
        int middle = (b.x0 + b.x1) / 2, foot = b.y1 - 13;
        if (b.figure == null) Icon.PLUS.draw(g, middle - 5, (b.y0 + foot) / 2 - 5, on ? Ui.gold() : Ui.soft());
        else {
            JsonObject wears = own ? person != null ? person.deepCopy() : new JsonObject() : model().deepCopy();
            wears.addProperty("bust", b.figure.id);
            doll.wear(wears);
            small.view(244, 5, 1.1f);
            small.layout(b.x0 + 2, b.y0 + 4, b.x1 - 2, foot - 2);
            small.fit(0.6f, Math.max(1.9f, doll.tall()));
            small.render(g, moves.pose(lit ? WAVE : STAND));
        }
        String name = I18n.get("mce.person.body." + (b.figure == null ? "own" : b.figure.id));
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        Ui.centered(g, font, Ui.fit(font, name, b.x1 - b.x0 - 6), middle, foot, on ? Ui.gold() : Ui.text());
        g.pose().popPose();
    }

    /** The world goes on, and with it the sounds that are to be heard. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        for (Body b : bodies) {
            if (!b.over(mx, my)) continue;
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
            body(b.figure);
            return true;
        }
        return look.press(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return look.drag(dx, dy)
                || getFocused() instanceof HeightSlider s && s.mouseDragged(mx, my, button, dx, dy)
                || getFocused() instanceof SpeedSlider s && s.mouseDragged(mx, my, button, dx, dy)
                || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        look.release();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return super.mouseScrolled(mx, my, dx, dy) || look.zoom(mx, my, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            make();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
