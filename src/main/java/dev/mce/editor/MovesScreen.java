package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Hero;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** All movements side by side, each of them moving, to take one of them (D145). */
final class MovesScreen extends Screen {
    private static final int TOP = 26, LEFT = 8, LIST = 104, ROW = 15, SIDE = 146;

    /**
     * What is asked for.
     *
     * @param field which field it is for
     * @param who whose body shows it: a character, or "me"
     * @param now the one that is there, or an empty text
     * @param take gets the id
     * @param change opens the one that was picked as one of the story's own; null: not here
     * @param fresh makes a new one; null: not here
     *     <p>What is offered as "none" has a button of its own.
     */
    record Ask(
            String field,
            String who,
            String now,
            List<Suggest.Option> all,
            Consumer<String> take,
            Consumer<String> change,
            Runnable fresh) {}

    private final Screen back;
    private final Ask ask;
    private final MoveGroups groups;
    private final Suggest.Option none;
    private final WhoDoll doll = new WhoDoll();
    private final FigureView big = new FigureView();
    private final MoveGrid grid;
    private String group, picked;
    private EditBox find;
    private UiButton take, change;
    private boolean turning;
    private long clicked;

    private MovesScreen(Screen back, Ask ask) {
        super(Component.translatable("mce.moves.title"));
        this.back = back;
        this.ask = ask;
        none = ask.all.stream().filter(MovesScreen::isNone).findFirst().orElse(null);
        groups = MoveGroups.of(ask.all.stream()
                .filter(o -> !o.value().equals(FormEdit.NEW) && !isNone(o))
                .toList());
        picked = ask.now;
        group = picked.isEmpty() ? groups.forField(ask.field) : groups.of(picked);
        doll.of(ask.who);
        grid = new MoveGrid(this::body);
    }

    static void ask(Ask ask) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new MovesScreen(mc.screen, ask));
    }

    private static boolean isNone(Suggest.Option o) {
        return o.value().equals("mce:none") || o.value().equals("none");
    }

    /** Any movement for this body; what it is like is told with it. */
    static void any(Suggest.Known known, String who, String now, BiConsumer<String, AnimDef> take) {
        WhoDoll doll = new WhoDoll();
        ask(new Ask("", who, now, known.of("animation"), id -> take.accept(id, doll.def(id)), null, null));
    }

    /** Whose body an actor of a scene has. */
    static String body(DocTree tree, String actor) {
        if (tree.doc.get("actors") instanceof JsonArray all)
            for (JsonElement e : all)
                if (e instanceof JsonObject o && o.has("npc") && o.has("id") && o.get("id").getAsString().equals(actor))
                    return o.get("npc").getAsString();
        return Hero.ME;
    }

    @Override
    protected void init() {
        String looked = find == null ? "" : find.getValue();
        grid.layout(LEFT + LIST + 8, TOP, width - SIDE - 18, height - 8);
        find = new UiField(font, LEFT, height - 24, LIST, 16);
        find.setHint(Component.translatable("mce.editor.find").withColor(Ui.off()));
        find.setValue(looked);
        find.setResponder(s -> look());
        addRenderableWidget(find);
        int x = width - SIDE - 8, y = height - 24;
        addRenderableWidget(new UiButton(Component.translatable("gui.back"), x, y, SIDE, 18, this::onClose).icon(Icon.BACK));
        if (ask.fresh != null)
            addRenderableWidget(new UiButton(
                            Component.translatable("mce.editor.new_one.animation"), x, y -= 21, SIDE, 18, () -> {
                                onClose();
                                ask.fresh.run();
                            })
                    .icon(Icon.PLUS));
        if (none != null)
            addRenderableWidget(new UiButton(Component.literal(none.label()), x, y -= 21, SIDE, 18, () -> {
                        onClose();
                        ask.take.accept(none.value());
                    })
                    .icon(Icon.CROSS));
        change = null;
        if (ask.change != null) {
            change = new UiButton(Component.translatable("mce.editor.own.change"), x, y -= 21, SIDE, 18, () -> {
                        onClose();
                        ask.change.accept(picked);
                    })
                    .icon(Icon.PENCIL);
            addRenderableWidget(change);
        }
        take = new UiButton(Component.translatable("mce.moves.take"), x, y - 21, SIDE, 18, this::take).icon(Icon.CHECK);
        addRenderableWidget(take);
        look();
        grid.to(picked);
    }

    private void look() {
        String want = find.getValue().strip().toLowerCase(Locale.ROOT);
        grid.shown = want.isEmpty()
                ? groups.all().getOrDefault(group, List.of())
                : groups.all().getOrDefault(MoveGroups.EVERY, List.of()).stream()
                        .filter(o -> (o.label() + " " + o.value()).toLowerCase(Locale.ROOT).contains(want))
                        .sorted(java.util.Comparator.comparingInt(o -> want.isEmpty() ? 0 : SuggestBox.far(o, want)))
                        .toList();
        picked = grid.found(want, picked);
        grid.cut();
    }

    private void take() {
        if (picked.isEmpty()) return;
        String id = picked;
        onClose();
        ask.take.accept(id);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    // --- picture ---

    private int groupAt(double mx, double my) {
        int i = (int) Math.floor((my - TOP - 4) / ROW);
        return mx < LEFT || mx >= LEFT + LIST || i < 0 || i >= groups.all().size() ? -1 : i;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, title.getString(), 10, 9);
        list(g, mx, my);
        int over = grid.at(mx, my);
        grid.render(g, font, over, picked);
        if (grid.shown.isEmpty())
            Ui.centered(g, font, I18n.get("mce.editor.find.none"), (LEFT + LIST + width - SIDE) / 2f, TOP + 30, Ui.muted());
        side(g, over < 0 ? picked : grid.shown.get(over).value());
        take.active = !picked.isEmpty();
        if (change != null) change.active = !picked.isEmpty();
        for (var r : renderables) r.render(g, mx, my, partial);
    }

    private void body(GuiGraphics g, String id, int x0, int y0, int x1, int y1, boolean on) {
        view(doll.figure, id, 1.12f);
        doll.figure.layout(x0, y0, x1, y1);
        doll.show(g, doll.figure, id, on);
    }

    /** Faces from near, steps and blows more from the side. */
    private void view(FigureView f, String id, float zoom) {
        String g = groups.of(id);
        f.face(g.equals(MoveGroups.FACE));
        if (!g.equals(MoveGroups.FACE)) f.view(g.equals("go") || g.equals("climb") || g.equals("work") ? 232 : 206, 8, zoom);
    }

    private void list(GuiGraphics g, int mx, int my) {
        g.drawManaged(() -> groups(g, mx, my));
    }

    private void groups(GuiGraphics g, int mx, int my) {
        Ui.panel(g, LEFT, TOP, LEFT + LIST, TOP + 8 + groups.all().size() * ROW);
        int over = groupAt(mx, my), i = 0;
        boolean looking = !find.getValue().isBlank();
        for (var e : groups.all().entrySet()) {
            int y = TOP + 4 + i * ROW;
            boolean on = !looking && e.getKey().equals(group);
            if (on || i == over) g.fill(LEFT + 3, y, LEFT + LIST - 3, y + ROW, on ? Ui.picked() : Ui.HOVER);
            int ink = on ? Ui.gold() : i == over ? Ui.text() : Ui.soft();
            String n = String.valueOf(e.getValue().size());
            g.drawString(font, Ui.fit(font, MoveGroups.name(e.getKey()), LIST - 34), LEFT + 8, y + 4, ink, false);
            g.drawString(font, n, LEFT + LIST - 8 - font.width(n), y + 4, Ui.muted(), false);
            i++;
        }
    }

    /** The one under the mouse, or the picked one, in large. */
    private void side(GuiGraphics g, String id) {
        int x = width - SIDE - 8, y = take.getY() - 6;
        Ui.panel(g, x, TOP, x + SIDE, y);
        if (id.isEmpty()) {
            int row = TOP + 30;
            for (var s : Ui.rows(font, I18n.get("mce.moves.hint"), SIDE - 20, 6)) {
                Ui.centered(g, font, s, x + SIDE / 2f, row, Ui.muted());
                row += 11;
            }
            return;
        }
        if (!turning && !turned) view(big, id, 1);
        big.layout(x + 2, TOP + 4, x + SIDE - 2, y - 36);
        doll.show(g, big, id, true);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        var name = groups.all().get(MoveGroups.EVERY).stream()
                .filter(o -> o.value().equals(id))
                .findFirst();
        var rows = Ui.rows(font, name.map(MoveGrid::words).orElse(id), SIDE - 12);
        int row = y - 25 - (rows.size() - 1) * 10;
        for (var s : rows) {
            Ui.centered(g, font, s, x + SIDE / 2f, row, Ui.text());
            row += 10;
        }
        AnimDef d = doll.def(id);
        if (!d.keys().isEmpty())
            Ui.centered(
                    g,
                    font,
                    I18n.get(
                            d.loop() ? "mce.moves.loops" : d.hold() ? "mce.moves.holds" : "mce.moves.once",
                            String.format(Locale.ROOT, "%.1f", d.length() / 20.0)),
                    x + SIDE / 2f,
                    y - 13,
                    Ui.muted());
        g.pose().popPose();
    }

    // --- input ---

    private boolean turned;

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        int in = groupAt(mx, my);
        if (in >= 0) {
            group = List.copyOf(groups.all().keySet()).get(in);
            find.setValue("");
            grid.top();
            look();
            return true;
        }
        if (big.over(mx, my)) return turning = turned = true;
        int i = grid.at(mx, my);
        if (i < 0) return false;
        String id = grid.shown.get(i).value();
        boolean again = id.equals(picked) && net.minecraft.Util.getMillis() - clicked < 400;
        clicked = net.minecraft.Util.getMillis();
        picked = id;
        turned = false;
        if (again) take();
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!turning) return super.mouseDragged(mx, my, button, dx, dy);
        big.turn(dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        turning = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        grid.scroll(dy);
        return true;
    }

    /** Typing looks for something at once. */
    @Override
    public boolean charTyped(char c, int mods) {
        if (getFocused() != find) setFocused(find);
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && !find.getValue().isEmpty()) {
            find.setValue("");
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            take();
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            setFocused(find);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
