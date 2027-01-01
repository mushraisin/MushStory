package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiCard;
import dev.mce.client.ui.UiField;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * What the editor key opens (D77): what to make, in plain words. On the left what is there already, on the
 * right an empty beginning of each kind and ready things to take and change.
 */
final class HomeScreen extends Screen implements Side.On, TopBar.On {
    /** The kinds a beginner makes, in this order. */
    private static final List<String> BLANK = List.of(
            "scene", "play", "npc", "dialogue", "quest", "trigger", "realm", "role", "panel", "note", "effect", "animation");

    /** What to begin with; they stand first. */
    private static final List<String> FIRST = List.of("beginning", "story", "wounded");

    private static final int TOP = 26;

    private final EditorSession session;
    private JsonObject all;
    private String locale = Minecraft.getInstance().options.languageCode;
    private final CardList list = new CardList();
    private String message = "";
    private UiField find;
    private String wanted = "";
    private TopBar bar;
    private NameCard naming;
    private RecipeMaker maker;

    HomeScreen(EditorSession session) {
        super(Component.translatable("mce.editor.home"));
        this.session = session;
    }

    static void open(EditorSession session) {
        Minecraft.getInstance().setScreen(new HomeScreen(session));
    }

    @Override
    protected void init() {
        session.listen(
                l -> {
                    all = l;
                    locale = l.get("locale").getAsString();
                    rebuildWidgets();
                },
                d -> Opened.show(this, session, d),
                this::result);
        if (all == null) session.request("list", "", "");
        bar = new TopBar(this, left(), this::addRenderableWidget).back(this::onClose);
        search();
        place();
        if (naming != null) naming.put(this::addRenderableWidget, font, width, height);
        else setFocused(null);
    }

    @Override
    public void tick() {
        if (naming != null) naming.tick(this);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (naming == null && maker == null && !find.isFocused()) setFocused(find); // one types right away
        return super.charTyped(c, mods);
    }

    /** All that has the word stays. */
    private void search() {
        find = new UiField(font, width - 220, 2, 160, 15);
        find.setHint(Component.translatable("mce.editor.home.find").withStyle(ChatFormatting.DARK_GRAY));
        find.setValue(wanted);
        find.active = naming == null;
        find.setResponder(v -> {
            if (v.equals(wanted)) return;
            wanted = v;
            list.first();
            place();
        });
        addRenderableWidget(find);
    }

    private boolean fits(String... words) {
        String all = String.join(" ", words).toLowerCase(Locale.ROOT);
        for (String w : wanted.toLowerCase(Locale.ROOT).strip().split("\\s+")) if (!all.contains(w)) return false;
        return true;
    }

    /** What holds for the whole story: how it begins, and wounds, hunger, the bag, the map... (D146) */
    void rules() {
        String story = story();
        for (Suggest.Option o : session.known.of("project")) {
            if (!o.value().startsWith(story + ":")) continue;
            session.request("open", "project", o.value());
            return;
        }
        Opened.show(this, session, Templates.fresh("project", story + ":main"), locale);
    }

    private List<JsonObject> docs(String kind) {
        List<JsonObject> out = new ArrayList<>();
        if (all == null || !all.getAsJsonObject("kinds").has(kind)) return out;
        for (JsonElement e : all.getAsJsonObject("kinds").getAsJsonArray(kind)) out.add(e.getAsJsonObject());
        return out;
    }

    /** The story new things go into: the one worked on, else the first the author has made in this world. */
    private String story() {
        if (session.story != null) return session.story;
        for (String kind : Kinds.ALL)
            for (JsonObject d : docs(kind))
                if (EditorKnown.own(d)) {
                    String id = d.get("id").getAsString();
                    return id.substring(0, id.indexOf(':'));
                }
        return "mystory";
    }

    private int left() {
        return session.side.left(width);
    }

    @Override
    public void go(Runnable then) {
        then.run();
    }

    @Override
    public String here() {
        return "learn";
    }

    @Override
    public boolean busy() {
        return naming != null || maker != null;
    }

    // --- what to make ---

    private void place() {
        list.cards.forEach(this::removeWidget);
        list.begin(left() + 8, TOP, width, height - 18);
        List<Recipe> ready = Recipe.ALL.stream().map(Recipe::load).toList();
        for (String name : FIRST) if (dev.mce.core.Ready.here() || !name.equals("wounded")) recipe(Recipe.load(name));
        list.head(I18n.get("mce.editor.home.start"));
        for (String kind : BLANK) {
            Component name = Component.translatable("mce.editor.home.new." + kind);
            if (fits(name.getString())) small(Kinds.icon(kind), name, () -> blank(kind));
        }
        list.head(I18n.get("mce.editor.home.blank"));
        for (var thing : List.of(dev.mce.runtime.stage.GateBlock.block().asItem(), dev.mce.runtime.stage.LightBlock.item(), dev.mce.runtime.play.StillBowl.item())) {
            if (thing == dev.mce.runtime.play.StillBowl.item() && !dev.mce.core.Ready.here()) continue;
            Component name = thing.getDescription();
            if (fits(name.getString(), I18n.get("mce.editor.home.things"))) small(Icon.WORLD, name, () -> hand(thing));
        }
        list.head(I18n.get("mce.editor.home.things"));
        for (Lesson l : Lesson.ALL) {
            Component name = Component.translatable("mce.editor.lesson." + l.name());
            if (fits(name.getString(), I18n.get("mce.editor.home.learn")))
                small(Icon.NOTE, name, () -> session.lessons.start(l));
        }
        list.head(I18n.get("mce.editor.home.learn"));
        for (String group : List.of("film", "talk", "play", "world")) {
            for (Recipe r : ready) if (r.group().equals(group) && !FIRST.contains(r.name()) && dev.mce.core.Ready.plays(r.body().toString())) recipe(r);
            list.head(I18n.get("mce.editor.home.group." + group));
        }
        list.show(this::addWidget, I18n.get("mce.editor.home.nothing"));
        scroll(0);
    }

    /** It is in the hand and the author stands in the world. */
    private void hand(net.minecraft.world.item.Item thing) {
        var p = minecraft.player;
        if (!p.isCreative()) {
            message = I18n.get("mce.editor.home.creative");
            return;
        }
        p.getInventory().setPickedItem(thing.getDefaultInstance());
        int slot = p.getInventory().selected;
        minecraft.gameMode.handleCreativeModeItemAdd(p.getInventory().getItem(slot), 36 + slot);
        minecraft.setScreen(null);
        p.displayClientMessage(Component.translatable("mce.editor.home.put"), true);
    }

    private void small(Icon icon, Component name, Runnable does) {
        list.add(new UiCard(icon, name, "", 0, 0, list.wide, CardList.SMALL, does));
    }

    private void recipe(Recipe r) {
        Component name = Component.translatable(r.key("title"));
        String about = I18n.get(r.key("about"));
        if (fits(name.getString(), about))
            list.add(new UiCard(r.icon(), name, about, 0, 0, list.wide, CardList.BIG, () -> take(r)));
    }

    private void scroll(double by) {
        list.scroll(by, naming == null && maker == null);
    }

    private void ask(String title, String name, NameCard.Then then) {
        naming = new NameCard(I18n.get(title), name, story(), session, then, () -> {
            naming = null;
            rebuildWidgets();
        });
        rebuildWidgets();
    }

    void blank(String kind) {
        if (kind.equals("trigger"))
            minecraft.setScreen(new WhenScreen(this, (when, does, name) -> blank(kind, name, when, does)));
        else blank(kind, session.known.fresh(kind, I18n.get("mce.editor.home.name." + kind)), "", "");
    }

    private void blank(String kind, String called, String when, String does) {
        ask("mce.editor.home.new." + kind, called, (id, name) -> {
            naming = null;
            began(id);
            DocTree tree = Templates.fresh(kind, id);
            if (!when.isEmpty()) WhenScreen.put(tree, when, does, session.known);
            tree.call(name);
            SpotEdit.first(session, tree, () -> Opened.show(this, session, tree, locale));
        });
    }

    private void take(Recipe r) {
        ask(r.key("title"), I18n.get(r.key("title")), (id, name) -> {
            naming = null;
            began(id);
            maker = new RecipeMaker(r, id, name, session, locale);
            message = maker.next();
            rebuildWidgets();
        });
    }

    boolean naming() {
        return naming != null;
    }

    private void began(String id) {
        session.story = id.substring(0, id.indexOf(':'));
    }

    private void result(JsonObject r) {
        message = EditorText.result(r);
        if (maker == null) return;
        String raw = r.get("message").getAsString();
        if (!raw.startsWith("mce.editor.saved:") && !raw.startsWith("mce.editor.anchor_set:")) {
            maker = null; // the message says what went wrong
            return;
        }
        String told = maker.next();
        if (!told.isEmpty()) {
            message = told;
            return;
        }
        RecipeMaker done = maker;
        maker = null;
        done.show(this);
    }

    // --- input and drawing ---

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll(-dy * 24);
        return true;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (naming != null && naming.key(code)) return true;
        return super.keyPressed(code, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        bar.render(g, Icon.PLUS, title.getString(), false);
        list.render(g, font, mx, my, partial);
        String told = message.isEmpty() ? I18n.get("mce.editor.home.hint") : message;
        g.drawString(
                font,
                Ui.fit(font, told, width - left() - 20),
                left() + 8,
                height - 12,
                message.startsWith("!") ? Ui.red() : message.isEmpty() ? Ui.muted() : Ui.gold());
        g.pose().pushPose();
        g.pose().translate(0, 0, naming == null ? 0 : 200); // the words of the cards stay under it
        if (naming != null) naming.back(g, font);
        for (var w : renderables) w.render(g, mx, my, partial);
        g.pose().popPose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
