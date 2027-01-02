package dev.mce.editor;

import dev.mce.client.DressEvent;
import dev.mce.client.Young;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Figure;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

/** A skin put together by the author: a body or a ready skin, and clothes over it, each in any colour (D260). */
final class WardrobeScreen extends Screen {
    private static final int LEFT = 8, TOP = 26, TABS = 92, SIDE = 150, ROW = 17, SWATCH = 14;
    private static final String BASE = "base", STAND = "mce:breathe", WAVE = "mce:wave";

    /**
     * @param now the skin worn now, may be empty
     * @param she who it is, for the first look
     * @param all skins to begin with
     * @param take the picture when it is done
     */
    record Ask(String now, boolean she, Figure figure, String name, List<Suggest.Option> all, Consumer<SkinPick> take) {}

    private final Screen back;
    private final Ask ask;
    private final WardrobeLook look;
    private final WhoDoll moves = new WhoDoll();
    private final FigureView small = new FigureView(), big = new FigureView();
    private final MoveGrid grid = new MoveGrid(this::body);
    private final ColorBox colour = new ColorBox();
    private final Map<String, List<Integer>> last = new HashMap<>();
    private final Deque<Dress> before = new ArrayDeque<>(), after = new ArrayDeque<>();
    private final Random chance = new Random();
    private SkinDoll doll;
    private Dress dress;
    private String kind, piece = "", message = "";
    private boolean turning, behind;
    private UiButton undo, redo;

    private WardrobeScreen(Screen back, Ask ask, WardrobeLook look) {
        super(Component.translatable("mce.wardrobe.title"));
        this.back = back;
        this.ask = ask;
        this.look = look;
        var made = NeoForge.EVENT_BUS.post(new DressEvent(ask.now)).text().flatMap(Dress::read);
        boolean own = ask.now.isEmpty();
        dress = made.orElseGet(() -> own ? WardrobeIdeas.first(ask.she) : WardrobeIdeas.first(ask.she).with(List.of()).with(ask.now, SkinsScreen.slim(ask.now)));
        kind = made.isPresent() || own ? "top" : "over";
        grid.marked = id -> kind.equals(BASE) ? id.equals(dress.base()) : dress.has(id);
    }

    static void ask(Ask ask) {
        Minecraft mc = Minecraft.getInstance();
        try {
            mc.setScreen(new WardrobeScreen(mc.screen, ask, new WardrobeLook()));
        } catch (IOException e) {
            LoggerFactory.getLogger("MCE/Editor/").error("The wardrobe cannot be opened", e);
        }
    }

    // --- the window ---

    @Override
    protected void init() {
        colour.close();
        doll = new SkinDoll(minecraft.player);
        small.init(doll);
        big.init(doll);
        big.view(behind ? 30 : 206, 8, 1);
        int x = width - SIDE - 8, y = height - 24, half = (SIDE - 4) / 2;
        grid.layout(LEFT + TABS + 6, TOP, x - 10, height - 8);
        List<String> tabs = new ArrayList<>(List.of(BASE));
        tabs.addAll(Tailor.KINDS);
        int step = Math.min(ROW + 2, (height - 8 - TOP) / tabs.size());
        for (int i = 0; i < tabs.size(); i++) {
            String k = tabs.get(i);
            addRenderableWidget(new UiButton(Component.translatable("mce.wardrobe." + k), LEFT, TOP + i * step, TABS, step - 2, () -> {
                        kind = k;
                        behind = k.equals("cloak");
                        piece = "";
                        grid.top();
                        rebuildWidgets();
                    })
                    .picked(k.equals(kind)));
        }
        addRenderableWidget(new UiButton(Component.translatable("gui.back"), x, y, half, 18, this::onClose).icon(Icon.BACK));
        addRenderableWidget(new UiButton(Component.translatable("mce.wardrobe.take"), x + half + 4, y, half, 18, this::take).icon(Icon.CHECK).primary());
        undo = addRenderableWidget(new UiButton(Component.empty(), x, y -= 21, 20, 18, () -> step(before, after)).icon(Icon.UNDO));
        redo = addRenderableWidget(new UiButton(Component.empty(), x + 23, y, 20, 18, () -> step(after, before)).icon(Icon.REDO));
        addRenderableWidget(new UiButton(Component.translatable("mce.wardrobe.chance"), x + 46, y, SIDE - 46, 18, () -> {
                    set(WardrobeIdeas.chance(dress, look.tailor, ask.she, chance));
                    shown();
                })
                .icon(Icon.SPARK));
        shown();
        if (piece.isEmpty()) dress.worn().stream().filter(w -> w.kind().equals(kind)).findFirst().ifPresent(w -> piece = w.piece());
        if (!piece.isEmpty()) grid.to(piece);
        big.layout(x + 2, TOP + 4, x + SIDE - 2, colours() - 6);
    }

    private void shown() {
        if (kind.equals(BASE)) {
            List<Suggest.Option> all = new ArrayList<>(List.of(new Suggest.Option("", I18n.get("mce.wardrobe.none"))));
            all.addAll(ask.all);
            grid.shown = all;
        } else
            grid.shown = look.tailor.of(kind).stream()
                    .map(p -> new Suggest.Option(p.id(), I18n.get("mce.wardrobe." + p.id().replace('/', '.'))))
                    .toList();
        grid.cut();
    }

    /** Where the colours begin, above the buttons. */
    private int colours() {
        return height - 24 - 21 - 6 - 2 * (SWATCH + 14);
    }

    // --- steps ---

    private void set(Dress d) {
        if (d.equals(dress)) return;
        remember();
        dress = d;
    }

    private void remember() {
        if (!dress.equals(before.peek())) before.push(dress);
        if (before.size() > 100) before.removeLast();
        after.clear();
    }

    private void step(Deque<Dress> from, Deque<Dress> to) {
        if (from.isEmpty()) return;
        to.push(dress);
        dress = from.pop();
        colour.close();
    }

    private void choose(String id) {
        message = "";
        if (kind.equals(BASE)) {
            if (look.fine(id)) {
                message = I18n.get("mce.wardrobe.fine");
                return;
            }
            Dress d = id.isEmpty() ? WardrobeIdeas.first(ask.she) : dress.with(id, SkinsScreen.slim(id));
            // the body of the skin below is not covered by another one; what was over it stays
            if (!id.isEmpty() && dress.base().isEmpty())
                d = d.with(d.worn().stream().filter(w -> !List.of("face", "hair", "beard", "top", "legs", "shoes", "skirt").contains(w.kind())).toList());
            set(d);
            return;
        }
        piece = id;
        set(tried(id, false));
    }

    /** @param on only to show it: what is worn stays on */
    private Dress tried(String id, boolean on) {
        Tailor.Piece p = look.tailor.piece(id);
        if (p == null) return dress;
        var w = new Dress.Worn(id, last.getOrDefault(id, WardrobeIdeas.colours(dress, p)));
        boolean needed = kind.equals("face") && dress.base().isEmpty(); // somebody without a body would be seen through
        return on || needed ? dress.on(w, Tailor.several(kind)) : dress.turn(w, Tailor.several(kind));
    }

    private void take() {
        try {
            SkinPick done = look.pick(dress, ask.name);
            if (done == null) return;
            onClose();
            ask.take.accept(done);
        } catch (IOException e) {
            message = "! " + e.getMessage();
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
        look.close();
    }

    // --- colours ---

    /** @param slot below zero for the skin, the hair and the eyes: -3, -2, -1 */
    private record Spot(int x, int y, String name, int slot, int rgb) {}

    private List<Spot> spots() {
        int x = width - SIDE - 8, y = colours(), third = SIDE / 3;
        List<Spot> out = new ArrayList<>();
        if (dress.base().isEmpty() || dress.worn().stream().anyMatch(w -> List.of("face", "hair", "beard").contains(w.kind()))) {
            out.add(new Spot(x, y, "mce.wardrobe.colour.skin", -3, dress.skin()));
            out.add(new Spot(x + third, y, "mce.wardrobe.colour.hair", -2, dress.hair()));
            out.add(new Spot(x + 2 * third, y, "mce.wardrobe.colour.eyes", -1, dress.eyes()));
        }
        dress.of(piece).ifPresent(w -> {
            for (int i = 0; i < w.colours().size(); i++)
                out.add(new Spot(x + i * third, y + SWATCH + 14, "mce.wardrobe.colour." + i, i, w.colours().get(i)));
        });
        return out;
    }

    private void paint(Spot s, int rgb) {
        if (s.slot < 0) dress = dress.with(s.slot + 3, rgb);
        else {
            dress = dress.paint(piece, s.slot, rgb);
            dress.of(piece).ifPresent(w -> last.put(piece, w.colours()));
        }
    }

    // --- picture ---

    /** Over a man or a child there is no form of a woman. */
    private Figure figure(Dress d) {
        OurSkins.Who w = OurSkins.ALL.get(d.base());
        return w != null && !w.she() ? Figure.USUAL : Young.figure(d.base(), ask.figure);
    }

    private void body(GuiGraphics g, String id, int x0, int y0, int x1, int y1, boolean on) {
        boolean head = List.of("face", "hair", "beard", "hat", "mask").contains(kind);
        Dress d = kind.equals(BASE) ? (id.isEmpty() ? WardrobeIdeas.first(ask.she) : dress.with(id, SkinsScreen.slim(id)).with(List.of())) : tried(id, true);
        ResourceLocation skin = look.of(d, false);
        if (skin == null) return;
        small.view(behind ? 30 : 206, 8, head ? 1 : 1.12f);
        small.layout(x0, y0, x1, y1);
        doll.form(figure(d), 1);
        doll.wear(skin, d.slim(), FaceDef.USUAL);
        if (head) small.fit(0.6f, 1.3f, 2.05f);
        else small.fit(0.6f, 1.9f);
        small.render(g, moves.pose(on && !head ? WAVE : STAND));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        look.frame();
        Deco.title(g, font, title.getString(), 10, 9);
        ResourceLocation now = look.of(dress, true);
        int x = width - SIDE - 8;
        Ui.panel(g, x, TOP, x + SIDE, colours() - 4);
        int over = colour.open() ? -1 : grid.at(mx, my);
        grid.render(g, font, over, piece);
        if (now != null) {
            doll.form(figure(dress), 1);
            doll.wear(now, dress.slim(), FaceDef.USUAL);
            big.fit(0.6f, 1.9f);
            big.render(g, moves.pose(STAND));
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (Spot s : spots()) {
            boolean hot = !colour.open() && over(s, mx, my);
            g.fill(s.x + 1, s.y + 1, s.x + SWATCH - 1, s.y + SWATCH - 1, 0xFF000000 | s.rgb);
            Ui.frame(g, s.x, s.y, s.x + SWATCH, s.y + SWATCH, hot ? Ui.gold() : Ui.soft());
            g.drawString(font, Ui.fit(font, I18n.get(s.name), SIDE / 3 - 2), s.x, s.y + SWATCH + 2, hot ? Ui.text() : Ui.muted(), false);
        }
        if (!message.isEmpty()) Ui.centered(g, font, Ui.fit(font, message, width - SIDE - TABS - 30), (LEFT + TABS + x) / 2f, 10, Ui.gold());
        g.pose().popPose();
        undo.active = !before.isEmpty();
        redo.active = !after.isEmpty();
        for (var r : renderables) r.render(g, mx, my, partial);
        colour.render(g, font, mx, my);
    }

    private static boolean over(Spot s, double mx, double my) {
        return mx >= s.x && my >= s.y && mx < s.x + SIDE / 3 - 2 && my < s.y + SWATCH + 11;
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (colour.click(mx, my)) return true;
        for (Spot s : spots())
            if (over(s, mx, my)) {
                colour.open(Math.min(s.x, width - 140), s.y - ColorBox.HEIGHT - 4, s.rgb, this::remember, c -> paint(s, c));
                return true;
            }
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        if (big.over(mx, my)) return turning = true;
        int i = grid.at(mx, my);
        if (i < 0) return false;
        choose(grid.shown.get(i).value());
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (colour.drag(mx, my)) return true;
        if (!turning) return super.mouseDragged(mx, my, button, dx, dy);
        big.turn(dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        turning = false;
        return colour.release() || super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (colour.open()) return true;
        if (big.over(mx, my)) big.zoom(mx, my, dy);
        else grid.scroll(dy);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return colour.type(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (colour.key(key)) return true;
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) step(hasShiftDown() ? after : before, hasShiftDown() ? before : after);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_Y) step(after, before);
        else return super.keyPressed(key, scan, mods);
        return true;
    }
}
