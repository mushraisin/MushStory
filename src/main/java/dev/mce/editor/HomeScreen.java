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
final class HomeScreen extends Screen {
    /** The kinds a beginner makes, in this order. */
    private static final List<String> BLANK = List.of("scene", "play", "npc", "dialogue", "quest", "trigger", "note");

    /** What to begin with; they stand first. */
    private static final List<String> FIRST = List.of("beginning", "story", "wounded");

    private static final int LEFT = 146, TOP = 30, LAST = 6;

    private final EditorSession session;
    private JsonObject all;
    private String locale = Minecraft.getInstance().options.languageCode;
    private final CardList list = new CardList();
    private String message = "";
    private UiField find;
    private String wanted = "";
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
        left();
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
        find = new UiField(font, width - 174, 7, 160, 16);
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

    // --- the left side: what is there already ---

    private void left() {
        int y = TOP + 12;
        for (String[] doc : last()) {
            String id = doc[1], name = session.known.called(doc[0], id);
            boolean own = own(doc[0], id);
            int wide = LEFT - 6 - (own ? 20 : 0);
            UiButton b = new UiButton(
                            Component.literal(Ui.fit(font, name, wide - 20)),
                            10,
                            y,
                            wide,
                            18,
                            () -> session.request("open", doc[0], id))
                    .icon(Kinds.icon(doc[0]));
            b.active = naming == null;
            addRenderableWidget(b);
            if (own) {
                Component away = Component.translatable("mce.editor.delete");
                UiButton bin = new UiButton(away, LEFT - 14, y, 18, 18, () -> session.erase.ask(this, doc[0], id));
                bin.setTooltip(Tooltip.create(away));
                bin.active = naming == null;
                addRenderableWidget(bin.icon(Icon.TRASH));
            }
            y += 20;
        }
        y = height - 172;
        side("stages", Icon.PLANET, y, () -> minecraft.setScreen(new StagesScreen(this, session)));
        y += 20;
        side("rules", Icon.STAR, y, this::rules);
        side("all", Icon.FOLDER, y + 20, () -> minecraft.setScreen(new BrowserScreen(session, null)));
        side("map", Icon.CHOICE, y + 40, () -> minecraft.setScreen(new StoryScreen(this, session, locale)));
        side("state", Icon.CHECK, y + 60, () -> minecraft.setScreen(new StateScreen(this, session)));
        side("theme", Icon.SKY, y + 80, () -> ThemeScreen.open(this));
        side("menu", Icon.PENCIL, y + 100, () -> minecraft.setScreen(new MenuEditor(this)));
        side("packs", Icon.FOLDER, y + 120, () -> minecraft.setScreen(new PacksScreen(this, session, story())));
    }

    /** What holds for the whole story: how it begins, and wounds, hunger, the bag, the map... (D146) */
    private void rules() {
        String story = story();
        for (JsonObject d : docs("project")) {
            String id = d.get("id").getAsString();
            if (!id.startsWith(story + ":")) continue;
            session.request("open", "project", id);
            return;
        }
        Opened.show(this, session, Templates.fresh("project", story + ":main"), locale);
    }

    private void side(String name, Icon icon, int y, Runnable does) {
        UiButton b = new UiButton(Component.translatable("mce.editor.home." + name), 10, y, LEFT - 6, 18, does);
        b.active = naming == null;
        addRenderableWidget(b.icon(icon));
    }

    private boolean own(String kind, String id) {
        return docs(kind).stream().anyMatch(d -> d.get("id").getAsString().equals(id) && EditorKnown.own(d));
    }

    /** What the author worked on last, or what their stories have. */
    private List<String[]> last() {
        List<String[]> out = new ArrayList<>(session.recent);
        for (String kind : BLANK)
            for (JsonObject d : docs(kind)) {
                String id = d.get("id").getAsString();
                boolean there = out.stream().anyMatch(o -> o[0].equals(kind) && o[1].equals(id));
                if (!there && EditorKnown.own(d)) out.add(new String[] {kind, id});
            }
        out.removeIf(o -> all != null && !session.known.has(o[0], o[1]));
        return out.subList(0, Math.clamp((height - TOP - 170) / 20, 0, Math.min(LAST, out.size())));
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

    // --- the right side: what to make ---

    private void place() {
        list.cards.forEach(this::removeWidget);
        list.begin(LEFT + 20, TOP, width, height - 22);
        List<Recipe> ready = Recipe.ALL.stream().map(Recipe::load).toList();
        for (String name : FIRST) recipe(Recipe.load(name));
        list.head(I18n.get("mce.editor.home.start"));
        for (String kind : BLANK) {
            Component name = Component.translatable("mce.editor.home.new." + kind);
            if (fits(name.getString())) small(Kinds.icon(kind), name, () -> blank(kind));
        }
        list.head(I18n.get("mce.editor.home.blank"));
        for (Lesson l : Lesson.ALL) {
            Component name = Component.translatable("mce.editor.lesson." + l.name());
            if (fits(name.getString(), I18n.get("mce.editor.home.learn")))
                small(Icon.NOTE, name, () -> session.lessons.start(l));
        }
        list.head(I18n.get("mce.editor.home.learn"));
        for (String group : List.of("film", "talk", "play", "world")) {
            for (Recipe r : ready) if (r.group().equals(group) && !FIRST.contains(r.name())) recipe(r);
            list.head(I18n.get("mce.editor.home.group." + group));
        }
        list.show(this::addWidget, I18n.get("mce.editor.home.nothing"));
        scroll(0);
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

    private void blank(String kind) {
        if (kind.equals("trigger"))
            minecraft.setScreen(new WhenScreen(this, (when, does, name) -> blank(kind, name, when, does)));
        else blank(kind, I18n.get("mce.editor.home.name." + kind), "", "");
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
        g.drawString(font, title, 12, 10, Ui.gold());
        g.drawString(font, Component.translatable("mce.editor.home.last"), 12, TOP, Ui.soft());
        if (all != null && last().isEmpty())
            for (int i = 0; i < 3 && I18n.exists("mce.editor.home.none." + i); i++)
                g.drawString(font, I18n.get("mce.editor.home.none." + i), 12, TOP + 16 + i * 10, Ui.muted());
        g.fill(LEFT + 12, TOP, LEFT + 13, height - 24, Ui.line());
        list.render(g, font, mx, my, partial);
        String told = message.isEmpty() ? I18n.get("mce.editor.home.hint") : message;
        g.drawString(
                font,
                Ui.fit(font, told, width - LEFT - 34),
                LEFT + 20,
                height - 15,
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
