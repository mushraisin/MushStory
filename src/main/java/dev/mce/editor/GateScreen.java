package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Where a gate leads (D231): opened with a click on it in the creative mode. */
final class GateScreen extends Screen {
    private static final int[] COLORS = {0x6FB4FF, 0x63E0D0, 0x7FD67A, 0xF2D27A, 0xFF9A5C, 0xF06A6A, 0xC68BFF, 0xE8EEFF};
    private static final int W = 280, H = 218, LABEL = 84;

    private final EditorSession session;
    private final JsonObject gate;
    private int x, y;

    GateScreen(EditorSession session, JsonObject gate) {
        super(Component.translatable("block.mce.gate"));
        this.session = session;
        this.gate = gate;
        session.request("list", "", "");
    }

    private String get(String what) {
        return gate.get(what).getAsString();
    }

    @Override
    protected void init() {
        session.listen(l -> rebuildWidgets(), d -> {}, r -> {
            if (r.has("message")) minecraft.player.displayClientMessage(Component.literal(EditorText.result(r)), true);
        });
        x = (width - W) / 2;
        y = (height - H) / 2;
        int at = x + LABEL, w = W - LABEL - 10;
        UiField name = new UiField(font, at, y + 26, w, 16);
        name.setMaxLength(60);
        name.setValue(get("name"));
        name.setHint(Component.translatable("mce.editor.gate.name.hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        name.setResponder(v -> gate.addProperty("name", v));
        addRenderableWidget(name);
        boolean many = gate.get("choice").getAsBoolean();
        pair(at, y + 48, w, "mce.editor.gate.many", "mce.editor.gate.one", many, on -> gate.addProperty("choice", on));
        int some = gate.getAsJsonArray("only").size();
        String where = !many ? Places.called(session, get("to")) : some == 0 ? I18n.get("mce.editor.gate.all") : I18n.get("mce.editor.gate.some", some);
        addRenderableWidget(new UiButton(Component.literal(Ui.fit(font, where, w - 26)), at, y + 70, w, 18, many ? () -> minecraft.setScreen(new GateWorlds(this, session, gate)) : this::place)
                .icon(many ? Icon.WORLD : Icon.PLANET));
        boolean walks = gate.get("walks").getAsBoolean();
        pair(at, y + 92, w, "mce.editor.gate.walk", "mce.editor.gate.click", walks, on -> gate.addProperty("walks", on));
        String quest = get("quest");
        addRenderableWidget(new UiButton(
                        Component.literal(quest.isEmpty() ? I18n.get("mce.editor.gate.always") : Ui.fit(font, session.known.called("quest", quest), w - 26)),
                        at,
                        y + 114,
                        w,
                        18,
                        this::quests)
                .icon(quest.isEmpty() ? Icon.CHECK : Icon.LOCK));
        boolean back = gate.get("both").getAsBoolean();
        pair(at, y + 158, w, "mce.editor.gate.back.yes", "mce.editor.gate.back.no", back, on -> gate.addProperty("both", on));
        addRenderableWidget(new UiButton(Component.translatable("mce.editor.save"), x + 10, y + H - 26, 126, 18, this::save).icon(Icon.SAVE).primary());
        addRenderableWidget(new UiButton(Component.translatable("gui.cancel"), x + 144, y + H - 26, W - 154, 18, this::onClose));
    }

    private void pair(int at, int top, int w, String yes, String no, boolean now, java.util.function.Consumer<Boolean> set) {
        int half = (w - 4) / 2;
        for (boolean on : new boolean[] {true, false})
            addRenderableWidget(new UiButton(Component.translatable(on ? yes : no), on ? at : at + half + 4, top, half, 18, () -> {
                        set.accept(on);
                        rebuildWidgets();
                    }))
                    .picked(now == on);
    }

    private void place() {
        Places.pick(this, session, "mce.editor.gate.to", get("place"), p -> {
            gate.addProperty("to", p);
            rebuildWidgets();
        });
    }

    private void quests() {
        PickScreen s = new PickScreen(this, "mce.editor.gate.quest");
        s.add("mce.editor.gate.open", Icon.CHECK, I18n.get("mce.editor.gate.always"), "", "");
        for (Suggest.Option o : session.known.of("quest"))
            s.add("mce.editor.gate.after", Icon.QUEST, session.known.called("quest", o.value()), "", o.value());
        s.then(q -> {
            gate.addProperty("quest", q);
            rebuildWidgets();
        });
        minecraft.setScreen(s);
    }

    private void save() {
        JsonObject o = gate.deepCopy();
        o.remove("at");
        o.remove("place");
        session.request("gate", get("at"), o.toString());
        minecraft.setScreen(null);
    }

    private int color(double mx, double my) {
        if (my < y + 136 || my >= y + 152) return -1;
        int i = (int) Math.floor((mx - x - LABEL) / 20);
        return i < COLORS.length ? i : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = color(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        gate.addProperty("color", COLORS[i]);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0x50000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Ui.panel(g, x, y, x + W, y + H);
        g.drawString(font, title, x + 10, y + 9, Ui.gold());
        String[] words = {"name", "leads", gate.get("choice").getAsBoolean() ? "worlds" : "to", "how", "open", "color", "back"};
        for (int i = 0; i < words.length; i++)
            g.drawString(font, I18n.get("mce.editor.gate.label." + words[i]), x + 10, y + 31 + i * 22, Ui.soft());
        for (int i = 0; i < COLORS.length; i++) {
            int cx = x + LABEL + i * 20, cy = y + 136;
            boolean on = gate.get("color").getAsInt() == COLORS[i], hot = color(mx, my) == i;
            g.fill(cx, cy, cx + 17, cy + 16, on ? Ui.gold() : hot ? Ui.soft() : Ui.line());
            g.fill(cx + 1, cy + 1, cx + 16, cy + 15, 0xFF000000 | COLORS[i]);
        }
        for (var w : renderables) w.render(g, mx, my, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
