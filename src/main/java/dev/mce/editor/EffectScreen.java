package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.EffectDef;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The editor of effects (D61): the effect lives in the middle, what it is made of is on the left, and all
 * about the picked particles on the right. Below is its time.
 */
final class EffectScreen extends StageScreen implements EffectPanel.Host {
    private static final int TOP = 24;

    private enum Hand {
        NONE,
        VIEW,
        PAN,
        TIME,
        LENGTH
    }

    private final EffectStage stage = new EffectStage();
    private final EffectGrips grips = new EffectGrips(stage);
    private final EffectPanel panel = new EffectPanel(this);
    private final LayerList layers = new LayerList();
    private final SuggestBox box = new SuggestBox();
    private final EffectStrip strip = new EffectStrip();
    private EffectDef effect;
    private double time;
    private boolean running = true, fitted, asking;
    private Hand hand = Hand.NONE;
    private UiButton play, where;

    EffectScreen(DocumentScreen doc, EditorSession session, DocTree tree, String locale) {
        super(doc, session, tree, locale);
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, r -> message = r.has("picture") ? arrived(r) : saver.result(r));
        stage.figure.init(minecraft);
        List<UiButton> made = new BarRow("mce.editor.effect.")
                .add("play", Icon.PLAY, this::togglePlay)
                .add("ready", Icon.EFFECT, this::ready)
                .add("where", Icon.NPC, this::nextWhere)
                .add("fit", Icon.EYE, this::fit)
                .add("test", Icon.WORLD, () -> message = saver.test())
                .add("save", Icon.SAVE, this::save)
                .add("next", Icon.NEXT, () -> UsedIn.offer(this, session, saver, tree, box))
                .add("back", Icon.BACK, this::onClose)
                .put(8, height - 22, width - 14, this::addRenderableWidget);
        play = made.get(0).primary();
        where = made.get(2);
        list(8, 5);
        words();
        changed();
    }

    private void words() {
        play.icon(running ? Icon.PAUSE : Icon.PLAY);
        play.setMessage(Component.translatable(running ? "mce.editor.effect.pause" : "mce.editor.effect.play"));
        where.setMessage(Component.translatable(
                "mce.editor.effect.where." + stage.where.name().toLowerCase(Locale.ROOT)));
    }

    // --- the document ---

    @Override
    public void begin() {
        history.remember(tree);
    }

    @Override
    public void changed() {
        message = "";
        LayerList.of(tree);
        var parsed = EffectDef.CODEC.parse(JsonOps.INSTANCE, layers.shown(tree.doc));
        effect = parsed.result().orElse(null);
        if (LayerList.of(tree).size() > 0)
            EffectDef.CODEC.parse(JsonOps.INSTANCE, tree.doc).error().ifPresent(e -> message = "! " + e.message());
        JsonObject layer = layers.layer(tree);
        panel.show(layer);
        grips.show(layer);
        if (!fitted && effect != null) fit();
    }

    private void fit() {
        fitted = true;
        if (effect != null) stage.fit(effect);
    }

    private int ticks() {
        return tree.doc.has("ticks") ? tree.doc.get("ticks").getAsInt() : 40;
    }

    private double full() {
        return effect == null ? ticks() : effect.over(ticks());
    }

    private void layer(LayerList.Did did) {
        JsonArray all = LayerList.of(tree);
        switch (did) {
            case ADD -> {
                if (all.size() < LayerList.MOST) add();
            }
            case COPY -> {
                if (all.size() >= LayerList.MOST) return;
                begin();
                add(layers.layer(tree).deepCopy());
            }
            case REMOVE -> {
                if (all.size() < 2) return;
                begin();
                all.remove(layers.picked);
                changed();
            }
            default -> changed();
        }
    }

    /** Asks for the shape of the new ones. */
    private void add() {
        List<Suggest.Option> all = EffectPieces.offers();
        box.near(LayerList.WIDTH + 80, 60);
        box.open(all, o -> {
            begin();
            add(JsonParser.parseString(EffectPieces.LAYERS.get(all.indexOf(o)).json())
                    .getAsJsonObject());
        });
    }

    private void add(JsonObject layer) {
        LayerList.of(tree).add(layer);
        layers.picked = LayerList.of(tree).size() - 1;
        changed();
    }

    /** One of the ready effects in place of this; each is seen as it is pointed at. */
    private void ready() {
        List<Suggest.Option> all = session.known.of("effect").stream()
                .filter(o -> o.value().startsWith("mce:"))
                .map(o -> new Suggest.Option(o.value().substring(4), o.label()))
                .toList();
        JsonObject was = tree.doc.deepCopy();
        box.near(width / 2.0, height);
        box.open(all, o -> {
            begin();
            take(EffectPieces.ready(o.value()));
        });
        box.tries(o -> take(o == null ? was : EffectPieces.ready(o.value())));
    }

    private void take(JsonObject from) {
        for (String k : new String[] {"ticks", "layers"}) {
            if (from.has(k)) tree.doc.add(k, from.get(k).deepCopy());
            else tree.doc.remove(k);
        }
        time = Math.min(20, ticks() / 2.0);
        fitted = false;
        changed();
    }

    // --- a picture of one's own ---

    @Override
    public void picture() {
        List<Suggest.Option> all = new ArrayList<>();
        all.add(new Suggest.Option("file", I18n.get("mce.editor.effect.from_file")));
        if (layers.layer(tree).has("picture"))
            all.add(new Suggest.Option("none", I18n.get("mce.editor.effect.without")));
        all.addAll(session.known.of("picture"));
        box.near(width - EffectPanel.WIDTH - 140, 90);
        box.open(all, o -> {
            if (o.value().equals("file")) {
                if (asking) return;
                asking = true;
                SkinPick.ask(this::onFilesDrop, () -> asking = false);
                return;
            }
            picture(o.value().equals("none") ? null : o.value());
        });
    }

    private void picture(String id) {
        JsonObject layer = layers.layer(tree);
        if (layer == null) return;
        begin();
        if (id == null) layer.remove("picture");
        else layer.addProperty("picture", id);
        changed();
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        try {
            EffectPick pick = EffectPick.read(files.get(0));
            session.picture(tree.ns, pick.name(), pick.png());
            message = I18n.get("mce.editor.saving");
        } catch (IOException e) {
            message = "! " + I18n.get(e.getMessage());
        }
    }

    private String arrived(JsonObject answer) {
        picture(answer.get("picture").getAsString());
        session.request("list", "", "");
        return EditorText.result(answer);
    }

    // --- time ---

    private void togglePlay() {
        running = !running;
        words();
    }

    private void nextWhere() {
        EffectStage.Where[] all = EffectStage.Where.values();
        stage.where = all[(stage.where.ordinal() + 1) % all.length];
        if (running) time = 0;
        words();
        fit();
    }

    @Override
    public void tick() {
        if (running && ++time > full() + 6) time = 0;
    }

    private int stripLeft() {
        return LayerList.WIDTH + 14;
    }

    private int stripRight() {
        return width - EffectPanel.WIDTH - 14;
    }

    private int stripTop() {
        return height - 24 - EffectStrip.HEIGHT;
    }

    // --- drawing ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        Ui.backdrop(g, width, height);
        boolean all = veil.open();
        stage.figure.layout(
                all ? stripLeft() : 0, all ? TOP : 0, all ? stripRight() : width, all ? stripTop() - 3 : height);
        stage.render(g, effect, time + (running ? partial : 0));
        g.pose().pushPose();
        g.pose().translate(0, 0, 500); // over the figure, which has a depth
        boolean own = stage.where != EffectStage.Where.MOVING && veil.handles() && !box.visible();
        if (own) {
            stage.figure.inside(g, () -> grips.render(g, mx, my));
            String told = stage.figure.over(mx, my) ? grips.told(mx, my) : null;
            if (told != null)
                StageScreen.told(g, font, I18n.get("mce.editor.effect.grip." + told), stripLeft(), TOP + 4);
        }
        veil.apply(this);
        if (all) panels(g, mx, my, partial);
        veil.render(g, font, width, 10, false, mx, my);
        g.pose().popPose();
    }

    private void panels(GuiGraphics g, int mx, int my, float partial) {
        for (var w : renderables) w.render(g, mx, my, partial);
        dev.mce.client.ui.Deco.title(g, font, title.getString() + (tree.dirty ? " *" : ""), 32, 9);
        layers.render(g, font, tree, 8, TOP, mx, my, height);
        panel.layout(width - EffectPanel.WIDTH - 8, TOP);
        strip.layout(stripLeft(), stripRight(), stripTop(), ticks(), full());
        strip.render(g, font, time, hand == Hand.LENGTH || hand == Hand.NONE && strip.onEnd(mx, my));
        if (!message.isEmpty()) StageScreen.told(g, font, message, stripLeft(), stripTop() - 20);
        box.render(g, font, mx, my, width / 2 + 60, height - 26);
        panel.render(g, font, mx, my);
    }

    // --- the mouse ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (box.visible()) {
            box.click(mx, my);
            return true;
        }
        if (veil.click(mx, my)) return true;
        if (veil.open()) {
            if (panel.click(mx, my, button) || super.mouseClicked(mx, my, button)) return true;
            LayerList.Did did = layers.click(tree, 8, TOP, mx, my, height);
            if (did != LayerList.Did.NOTHING) {
                layer(did);
                return true;
            }
            if (strip.over(mx, my)) {
                hand = strip.onEnd(mx, my) ? Hand.LENGTH : Hand.TIME;
                if (hand == Hand.LENGTH) begin();
                mouseDragged(mx, my, button, 0, 0);
                return true;
            }
        }
        if (!stage.figure.over(mx, my)) return true;
        boolean own = button == 0 && stage.where != EffectStage.Where.MOVING && veil.handles();
        if (own && grips.grab(mx, my)) return true;
        hand = button == 1 || Mods.shift() ? Hand.PAN : Hand.VIEW;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (panel.drag(mx, my)) return true;
        if (grips.drag(mx, my, this::begin)) {
            changed();
            return true;
        }
        switch (hand) {
            case VIEW -> stage.figure.turn(dx, dy);
            case PAN -> stage.figure.pan(dx, dy);
            case TIME -> {
                if (running) togglePlay();
                time = strip.time(mx);
            }
            case LENGTH -> {
                // the strip is as long as the effect, so it would run away from the mouse
                tree.doc.addProperty("ticks", (int) Math.clamp(Math.round(ticks() + dx), 1, 1200));
                changed();
            }
            default -> {
                return super.mouseDragged(mx, my, button, dx, dy);
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        hand = Hand.NONE;
        grips.release();
        panel.release();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (box.scroll(mx, my, -(int) Math.signum(dy) * 3)) return true;
        if (!panel.over(mx, my) && stage.figure.over(mx, my)) stage.figure.zoom(mx, my, dy);
        return true;
    }

    // --- the keyboard ---

    @Override
    public boolean charTyped(char c, int mods) {
        return box.type(c) || panel.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (box.key(code) || panel.key(code)) return true;
        if (veil.key(code, mods) || veil.back(code)) return true;
        if (history.key(tree, code, mods)) {
            changed();
            return true;
        }
        switch (code) {
            case GLFW.GLFW_KEY_SPACE -> togglePlay();
            case GLFW.GLFW_KEY_LEFT -> time = Math.max(0, time - 1);
            case GLFW.GLFW_KEY_RIGHT -> time = Math.min(full(), time + 1);
            case GLFW.GLFW_KEY_HOME -> fit();
            case GLFW.GLFW_KEY_DELETE -> layer(LayerList.Did.REMOVE);
            case GLFW.GLFW_KEY_S -> {
                if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) save();
            }
            default -> {
                return super.keyPressed(code, scan, mods);
            }
        }
        return true;
    }

    @Override
    void save() {
        panel.enter();
        super.save();
    }
}
