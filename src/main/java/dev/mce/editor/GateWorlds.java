package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiCard;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Which worlds the player may choose at a gate (D233): a click takes one in or out, a new one is made here too. */
final class GateWorlds extends Screen implements TopBar.On {
    private final Screen back;
    private final EditorSession session;
    private final JsonObject gate;
    private final CardList list = new CardList();
    private NameCard naming;
    private TopBar bar;

    GateWorlds(Screen back, EditorSession session, JsonObject gate) {
        super(Component.translatable("mce.editor.gate.worlds"));
        this.back = back;
        this.session = session;
        this.gate = gate;
    }

    private JsonArray only() {
        return gate.getAsJsonArray("only");
    }

    private int at(String id) {
        int i = 0;
        for (JsonElement e : only()) {
            if (e.getAsString().equals(id)) return i;
            i++;
        }
        return -1;
    }

    @Override
    protected void init() {
        session.listen(l -> {
            if (naming == null) rebuildWidgets();
        }, d -> Opened.show(this, session, d), r -> {});
        if (naming != null) {
            naming.put(this::addRenderableWidget, font, width, height);
            return;
        }
        bar = new TopBar(this, 0, this::addRenderableWidget).back(this::onClose);
        bar.add("mce.editor.gate.new", Icon.PLUS, this::name);
        bar.add("mce.editor.gate.every", Icon.CHECK, () -> {
            gate.add("only", new JsonArray());
            rebuildWidgets();
        });
        place();
    }

    private void place() {
        list.cards.forEach(this::removeWidget);
        int side = Math.max(12, (width - 700) / 2);
        list.begin(side, 30, width - side, height - 8);
        for (Suggest.Option o : session.known.of("realm")) {
            boolean in = only().isEmpty() || at(o.value()) >= 0;
            list.add(new UiCard(in ? Icon.CHECK : Icon.WORLD, Component.literal(session.known.called("realm", o.value())), "", 0, 0, list.wide, CardList.SMALL, () -> turn(o.value())));
        }
        list.head(I18n.get("mce.editor.kind.realm"));
        list.show(this::addWidget, I18n.get("mce.editor.home.nothing"));
    }

    /** While all are shown, the first click leaves only this one. */
    private void turn(String id) {
        int i = at(id);
        if (i >= 0) only().remove(i);
        else only().add(id);
        place();
    }

    private void name() {
        if (session.story == null && !session.known.stories().isEmpty()) session.story = session.known.stories().get(0);
        naming = new NameCard(I18n.get("mce.editor.home.new.realm"), session.known.fresh("realm", I18n.get("mce.editor.home.name.realm")), session.story == null ? "mystory" : session.story, session, (id, name) -> {
            DocTree made = Templates.fresh("realm", id);
            made.call(name);
            if (!only().isEmpty()) only().add(id);
            naming = null;
            rebuildWidgets();
            SpotEdit.first(session, made, () -> Opened.show(this, session, made, minecraft.getLanguageManager().getSelected()));
        }, () -> {
            naming = null;
            rebuildWidgets();
        });
        rebuildWidgets();
    }

    @Override
    public void tick() {
        if (naming != null) naming.tick(this);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        return naming != null && naming.key(key) || super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (naming == null) list.scroll(-dy * 24, true);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, Ui.deep(0xFF));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        if (naming == null) bar.render(g, null, title.getString(), false);
        if (naming == null) list.render(g, font, mx, my, partial);
        else naming.back(g, font);
        for (var w : renderables) w.render(g, mx, my, partial);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }
}
