package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Strokes;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.AnimDef.Face;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.FaceDef.Box;
import dev.mce.editor.FaceEdit.Part;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Speech;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * The face of a character (D57): boxes over its eyes, pupils, brows and mouth on the skin itself, a switch
 * for each, and the head beside it that shows at once how it looks around, talks and feels.
 */
final class FaceScreen extends Screen {
    private static final int TOP = 26, TOOLS = 146, ROW = 27;

    /** What a colour is picked from while the skin decides: white, blue, brown, red. */
    private static final int[] USUAL = {0xF4F4F4, 0x3E6FB0, 0x5C3A22, 0xA65A54};

    private final Screen back;
    private final EditorSession session;
    private final DocTree tree;
    private final Saver saver;
    private final FaceEdit edit;
    private final FaceCanvas canvas;
    private final FigureView figure = new FigureView();
    private final Map<Part, UiButton> parts = new EnumMap<>(Part.class);
    private final Map<Mood, UiButton> moods = new EnumMap<>(Mood.class);
    private final ColorBox colors = new ColorBox();
    private UiButton mirror, talk, looks;
    private SkinDoll doll;
    private Mood mood = Mood.NEUTRAL;
    private boolean talking, looking, turning;
    private long since = Util.getMillis();
    private int toolsX, headX;
    private String message = "";

    FaceScreen(Screen back, EditorSession session, DocTree tree, String locale) {
        super(Component.translatable("mce.editor.face.title", tree.name()));
        this.back = back;
        this.session = session;
        this.tree = tree;
        this.saver = new Saver(session, tree, locale);
        this.edit = new FaceEdit(tree);
        this.canvas = new FaceCanvas(edit);
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, r -> message = saver.result(r));
        int side = Math.min(height - TOP - 34, (width - TOOLS - 40) * 11 / 20);
        canvas.place(11, TOP + 1, side);
        toolsX = side + 22;
        headX = toolsX + TOOLS + 8;
        parts.clear();
        moods.clear();
        for (Part p : Part.values()) {
            String name = "mce.editor.face.part." + p.id;
            parts.put(p, button(name, toolsX, TOP + p.ordinal() * ROW, TOOLS - 24, 15, () -> canvas.part = p));
        }
        int y = TOP + Part.values().length * ROW + 4;
        mirror = button("mce.editor.face.both", toolsX, y, TOOLS, 15, () -> canvas.both = !canvas.both);
        button("mce.editor.face.find", toolsX, y + 18, TOOLS, 15, () -> edit.mark(canvas.part, null));
        button("mce.editor.face.none", toolsX, y + 36, TOOLS, 15, () -> edit.mark(canvas.part, List.of()));

        int right = width - 10, half = (right - headX - 3) / 2, rows = (Mood.values().length + 2) / 3, third = (right - headX - 6) / 3;
        int low = height - 36 - (rows + 1) * 16;
        figure.layout(headX, TOP, right, low - 4);
        talk = button("mce.editor.face.talk", headX, low, half, 14, () -> {
            talking = !talking;
            since = Util.getMillis();
        });
        looks = button("mce.editor.face.look_around", headX + half + 3, low, half, 14, () -> looking = !looking);
        for (Mood m : Mood.values()) {
            int i = m.ordinal();
            moods.put(
                    m,
                    button(
                            "mce.editor.value." + m.id,
                            headX + i % 3 * (third + 3),
                            low + 16 + i / 3 * 16,
                            third,
                            14,
                            () -> {
                                mood = m;
                                since = Util.getMillis();
                            }));
        }
        button("mce.editor.save", right - 136, height - 24, 66, 18, this::save).icon(Icon.SAVE);
        button("gui.back", right - 68, height - 24, 66, 18, this::onClose).icon(Icon.BACK);
    }

    private UiButton button(String text, int x, int y, int w, int h, Runnable does) {
        return addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, h, does));
    }

    private void save() {
        message = saver.save();
    }

    private JsonObject model() {
        return tree.doc.getAsJsonObject("model");
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (colors.click(mx, my)) return true;
        for (Part p : Part.values()) {
            int y = TOP + p.ordinal() * ROW;
            if (my >= y + 16 && my < y + 26 && mx >= toolsX + TOOLS - 32 && mx < toolsX + TOOLS) {
                boolean own = edit.color(p).isPresent();
                if (button == 1 || mx < toolsX + TOOLS - 21) {
                    if (own) edit.begin();
                    if (own) edit.color(p, null);
                } else {
                    canvas.part = p;
                    int low = Math.min(y + 28, height - ColorBox.HEIGHT - 4);
                    colors.open(
                            toolsX + 10,
                            low,
                            edit.color(p).orElse(USUAL[p.ordinal()]),
                            edit::begin,
                            c -> edit.color(p, c));
                }
                return true;
            }
            if (p.switched() && mx >= toolsX + TOOLS - 22 && mx < toolsX + TOOLS && my >= y && my < y + 15) {
                edit.turn(p);
                return true;
            }
        }
        if (canvas.press(mx, my, button)) return true;
        turning = figure.over(mx, my);
        return turning || super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (colors.drag(mx, my) || canvas.drag(mx, my)) return true;
        if (turning) figure.turn(dx, dy);
        return turning || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        turning = false;
        return colors.release() || canvas.release() || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (!figure.over(mx, my)) return false;
        figure.zoom(mx, my, dy);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return colors.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((mods & GLFW.GLFW_MOD_CONTROL) == 0 && colors.key(key)) return true;
        if (key == GLFW.GLFW_KEY_S && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            save();
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            edit.mark(canvas.part, List.of());
            return true;
        }
        return tree.history.key(tree, key, mods) || super.keyPressed(key, scan, mods);
    }

    // --- the picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        parts.forEach((p, b) -> b.picked(p == canvas.part));
        moods.forEach((m, b) -> b.picked(m == mood));
        mirror.picked(canvas.both);
        mirror.active = canvas.part != Part.MOUTH;
        talk.picked(talking);
        looks.picked(looking);
        super.render(g, mx, my, partial);
        dev.mce.client.ui.Deco.title(g, font, title.getString() + (tree.dirty ? " *" : ""), 10, 9);
        canvas.render(g, SkinDoll.texture(model()), mx, my);
        for (Part p : Part.values()) tool(g, p);
        int y = TOP + Part.values().length * ROW + 62;
        for (var row : Ui.rows(font, I18n.get("mce.editor.face.hint." + canvas.part.id), TOOLS)) {
            if (y > height - 40) break;
            g.drawString(font, row, toolsX, y, Ui.muted());
            y += 10;
        }
        head(g);
        colors.render(g, font, mx, my);
        g.drawString(font, message, 10, height - 18, message.startsWith("!") ? Ui.red() : Ui.gold());
    }

    /** The switch of a part and, under its name, where its places come from. */
    private void tool(GuiGraphics g, Part p) {
        int y = TOP + p.ordinal() * ROW;
        g.fill(toolsX, y + 16, toolsX + 3, y + 24, FaceCanvas.color(p));
        List<Box> now = canvas.boxes(p);
        String from = !edit.on(p)
                ? "off"
                : now.isEmpty() ? "nothing" : p.of(edit.face().marks()).isPresent() ? "marked" : "found";
        g.drawString(
                font, Ui.fit(font, I18n.get("mce.editor.face.is." + from), TOOLS - 42), toolsX + 7, y + 17, Ui.muted());
        Optional<Integer> own = edit.color(p);
        int x = toolsX + TOOLS - 20;
        if (own.isPresent()) Icon.CROSS.draw(g, x - 11, y + 16, Ui.muted());
        g.fill(x, y + 17, x + 18, y + 25, own.map(Ui::solid).orElse(Ui.inset()));
        if (own.isEmpty()) Strokes.line(g, x + 1, y + 24.5f, x + 17, y + 17.5f, 1, Ui.muted()); // as on the skin
        g.flush();
        Ui.frame(g, x, y + 17, x + 18, y + 25, Ui.soft());
        if (p.switched()) FormPaint.toggle(g, toolsX + TOOLS - 20, y + 3, edit.on(p));
    }

    private void head(GuiGraphics g) {
        if (doll == null || !doll.of(minecraft.player)) {
            doll = new SkinDoll(minecraft.player);
            figure.init(doll);
            figure.face(true);
        }
        doll.wear(model());
        figure.render(g, pose((Util.getMillis() - since) / 50.0));
    }

    private BodyPose pose(double ticks) {
        BodyPose out = new BodyPose();
        String text = talking ? I18n.get("mce.editor.face.sample") : "";
        double round = text.length() / Speech.PACE + 25;
        // the mood stays when the words begin anew
        Speech.apply(out, text, mood, ticks < round ? ticks : 5 + (ticks - 5) % (round - 5), Speech.PACE, 1);
        if (looking) {
            double t = Util.getMillis() / 50.0 / 14;
            out.face(Face.LOOK, new Vector3f((float) Math.sin(t) * 1.4f, (float) Math.sin(t * 0.6) * 0.9f, 0), 1);
        }
        return out;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
