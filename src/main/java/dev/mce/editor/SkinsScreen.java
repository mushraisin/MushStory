package dev.mce.editor;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.SkinEvent;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** A skin is chosen by what it looks like, those of the stories first (D146). */
final class SkinsScreen extends Screen {
    private static final int SIDE = 132, TOP = 26, LEFT = 8;
    private static final String WAVE = "mce:wave", STAND = "mce:breathe";

    /**
     * @param model the character's own look, for its face
     * @param take the skin and whether its arms are slim
     * @param file asks for a file, null where that is not possible
     * @param dress opens the wardrobe with this skin, null where that is not possible
     */
    record Ask(
            JsonObject model, String now, List<Suggest.Option> all, BiConsumer<String, Boolean> take, Runnable file, Consumer<JsonObject> dress) {}

    private final Screen back;
    private final Ask ask;
    private final WhoDoll moves = new WhoDoll();
    private final FigureView small = new FigureView(), big = new FigureView();
    private final MoveGrid grid = new MoveGrid(this::body);
    private SkinDoll doll;
    private String picked;
    private static final int TABS = 92;
    /** Chosen kinds of people, null for everybody; kept until the game is closed. */
    private static String who, theme;
    private EditBox find;
    private UiButton take, everywhere;
    private boolean turning, turned;
    private long clicked;

    private SkinsScreen(Screen back, Ask ask) {
        super(Component.translatable("mce.skins.title"));
        this.back = back;
        this.ask = ask;
        picked = ask.now;
    }

    static void ask(Ask ask) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new SkinsScreen(mc.screen, ask));
    }

    /** What the arms of a skin are like: told by its folder for those of the game, else by its picture. */
    static boolean slim(String id) {
        if (id.contains("/player/")) return id.contains("/slim/");
        ResourceLocation at = NeoForge.EVENT_BUS.post(new SkinEvent(id)).texture();
        if (at == null || !(Minecraft.getInstance().getTextureManager().getTexture(at) instanceof DynamicTexture t))
            return false;
        NativeImage image = t.getPixels();
        return image != null && SkinPick.slim(image.getWidth() / 64, (x, y) -> image.getPixelRGBA(x, y) >>> 24);
    }

    /** What a skin is called: its file, in plain words. */
    static String name(String id) {
        String file = id.substring(id.lastIndexOf('/') + 1).replace(".png", "");
        if (!id.contains("/player/")) return DocWords.plain(file);
        if (id.startsWith(EditorKnown.OURS)) return I18n.get("mce.skins.of." + file);
        return I18n.get("mce.skins." + (id.contains("/slim/") ? "slim" : "wide"), I18n.get("mce.skins.of." + file));
    }

    @Override
    protected void init() {
        doll = new SkinDoll(minecraft.player);
        small.init(doll);
        big.init(doll);
        String looked = find == null ? "" : find.getValue();
        int x = width - SIDE - 8, y = height - 24;
        grid.layout(LEFT + TABS + 6, TOP, x - 10, height - 8);
        int tab = TOP;
        for (String k : List.of("women", "men", "children", "old")) tab = tab(k, tab, k.equals(who), () -> who = k.equals(who) ? null : k);
        tab += 6;
        for (String k : OurSkins.THEMES) tab = tab("theme_" + k, tab, k.equals(theme), () -> theme = k.equals(theme) ? null : k);
        tab("own", tab + 6, "own".equals(theme), () -> theme = "own".equals(theme) ? null : "own");
        addRenderableWidget(new UiButton(Component.translatable("gui.back"), x, y, SIDE, 18, this::onClose).icon(Icon.BACK));
        if (ask.file != null)
            addRenderableWidget(new UiButton(Component.translatable("mce.skins.file"), x, y -= 21, SIDE, 18, () -> {
                        onClose();
                        ask.file.run();
                    })
                    .icon(Icon.PLUS));
        if (ask.dress != null)
            addRenderableWidget(new UiButton(Component.translatable("mce.skins.dress"), x, y -= 21, SIDE, 18, this::dress).icon(Icon.PENCIL));
        take = new UiButton(Component.translatable("mce.moves.take"), x, y -= 21, SIDE, 18, this::take).icon(Icon.CHECK);
        addRenderableWidget(take);
        find = new UiField(font, x, y - 20, SIDE, 16);
        find.setHint(Component.translatable("mce.editor.find").withColor(Ui.off()));
        find.setValue(looked);
        find.setResponder(s -> look());
        addRenderableWidget(find);
        everywhere = new UiButton(Component.empty(), (LEFT + TABS + width - SIDE) / 2 - 75, TOP + 44, 150, 18, () -> {
            who = theme = null;
            grid.top();
            rebuildWidgets();
        });
        addRenderableWidget(everywhere);
        look();
        grid.to(picked);
    }

    private int tab(String name, int y, boolean on, Runnable does) {
        int step = Math.min(19, (height - 8 - TOP - 12) / 11);
        addRenderableWidget(new UiButton(Component.translatable("mce.skins." + name), LEFT, y, TABS, step - 2, () -> {
                    does.run();
                    grid.top();
                    rebuildWidgets();
                })
                .picked(on));
        return y + step;
    }

    /** People of the chosen kind; skins of the author and of the game are not sorted, so they only come without one or among the own. */
    private static boolean fits(String id) {
        OurSkins.Who w = OurSkins.ALL.get(id);
        if ("own".equals(theme)) return w == null && !id.contains("/player/");
        if (w == null) return who == null && theme == null;
        return (theme == null || w.theme().equals(theme))
                && (who == null
                        || switch (who) {
                            case "women" -> w.she() && !w.age().equals("child");
                            case "men" -> !w.she() && !w.age().equals("child");
                            case "children" -> w.age().equals("child");
                            default -> w.age().equals("old");
                        });
    }

    private void look() {
        String want = find.getValue().strip().toLowerCase(Locale.ROOT);
        var found = ask.all.stream()
                .filter(o -> (MoveGrid.words(o) + " " + o.value()).toLowerCase(Locale.ROOT).contains(want))
                .sorted(java.util.Comparator.comparingInt(o -> want.isEmpty() ? 0 : SuggestBox.far(o, want)))
                .toList();
        grid.shown = found.stream().filter(o -> fits(o.value())).toList();
        everywhere.visible = grid.shown.isEmpty() && !found.isEmpty() && !want.isEmpty();
        everywhere.setMessage(Component.translatable("mce.skins.everywhere", found.size()));
        picked = grid.found(want, picked);
        grid.cut();
    }

    /** The picked skin with other clothes over it. */
    private void dress() {
        JsonObject with = ask.model.deepCopy();
        if (!picked.isEmpty()) with.addProperty("skin", picked);
        onClose();
        ask.dress.accept(with);
    }

    private void take() {
        if (picked.isEmpty()) return;
        onClose();
        ask.take.accept(picked, slim(picked));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    // --- picture ---

    private void body(GuiGraphics g, String id, int x0, int y0, int x1, int y1, boolean on) {
        small.view(206, 8, 1.12f);
        small.layout(x0, y0, x1, y1);
        body(g, small, id, on);
    }

    private void body(GuiGraphics g, FigureView in, String id, boolean on) {
        JsonObject look = ask.model.deepCopy();
        if (id.isEmpty()) look.remove("skin");
        else look.addProperty("skin", id);
        look.addProperty("slim", !id.isEmpty() && slim(id));
        OurSkins.suit(look, id);
        doll.wear(look);
        in.fit(0.6f, 1.9f);
        in.render(g, moves.pose(on ? WAVE : STAND));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        Deco.title(g, font, title.getString(), 10, 9);
        int over = grid.at(mx, my);
        grid.render(g, font, over, picked);
        if (grid.shown.isEmpty()) {
            boolean none = "own".equals(theme) && find.getValue().isBlank();
            int middle = (LEFT + TABS + width - SIDE) / 2;
            Ui.centered(g, font, I18n.get(none ? "mce.skins.own.none" : "mce.editor.find.none"), middle, TOP + 30, Ui.muted());
        }
        String id = over < 0 ? picked : grid.shown.get(over).value();
        int x = width - SIDE - 8, y = find.getY() - 6;
        Ui.panel(g, x, TOP, x + SIDE, y);
        if (!turning && !turned) big.view(206, 8, 1);
        big.layout(x + 2, TOP + 4, x + SIDE - 2, y - 22);
        body(g, big, id, false);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        Ui.centered(
                g,
                font,
                Ui.fit(font, id.isEmpty() ? I18n.get("mce.editor.offer") : called(id), SIDE - 10),
                x + SIDE / 2f,
                y - 14,
                id.isEmpty() ? Ui.muted() : Ui.text());
        g.pose().popPose();
        take.active = !picked.isEmpty();
        for (var r : renderables) r.render(g, mx, my, partial);
    }

    private String called(String id) {
        return ask.all.stream()
                .filter(o -> o.value().equals(id))
                .findFirst()
                .map(MoveGrid::words)
                .orElseGet(() -> name(id));
    }

    // --- input ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        if (big.over(mx, my)) return turning = turned = true;
        int i = grid.at(mx, my);
        if (i < 0) return false;
        String id = grid.shown.get(i).value();
        boolean again = id.equals(picked) && Util.getMillis() - clicked < 400;
        clicked = Util.getMillis();
        picked = id;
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
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            take();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
