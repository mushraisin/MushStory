package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/** Story browser (K): one tab per kind, the documents in it, and what to do with them (D16). */
final class BrowserScreen extends Screen {
    private static final String[] KINDS = Kinds.ALL;
    private static final int ROW = 12;

    private final EditorSession session;
    private JsonObject list;
    /** The language of the author; the server says the same with the list. */
    private String locale = Minecraft.getInstance().options.languageCode;

    private int tab;
    private int selected = -1;
    private int scroll;
    private String message = "";
    private EditBox find;
    private NameCard naming;
    /** What goes away with one more click. */
    private String leaving;

    private UiButton[] tabs;
    private UiButton home;
    private UiButton copy;
    /** What is asked for is to be copied, not opened. */
    private boolean copying;

    private String openNpc;

    @Override
    public void tick() {
        if (naming != null) naming.tick(this);
    }

    BrowserScreen(EditorSession session, String openNpc) {
        super(Component.translatable("mce.editor.title"));
        this.session = session;
        this.openNpc = openNpc;
    }

    @Override
    protected void init() {
        session.listen(this::onList, this::onDoc, r -> {
            message = EditorText.message(r.get("message").getAsString());
            session.request("list", "", "");
        });
        session.request("list", "", "");
        if (openNpc != null) session.request("open", "npc", openNpc);
        openNpc = null;
        tabs = new UiButton[KINDS.length];
        int[] at = Kinds.tabs(font, width - 22 - Help.room(font, this));
        boolean pictures = at[KINDS.length + 1] > 0;
        for (int i = 0; i < KINDS.length; i++) {
            int t = i;
            Runnable open = () -> {
                message = "";
                turnTo(t);
            };
            tabs[i] = addRenderableWidget(
                    new UiButton(Kinds.name(KINDS[i]), 10 + at[i], 8, at[i + 1] - at[i] - 2, 18, open));
            if (pictures) tabs[i].icon(Kinds.icon(KINDS[i]));
            tabs[i].picked(i == tab);
        }
        button("mce.editor.new", 10, 66, this::startNew).icon(Icon.PLUS);
        button("mce.editor.open", 78, 66, this::open).icon(Icon.FOLDER);
        button("mce.editor.test", 146, 66, () -> act("play")).icon(Icon.PLAY);
        button("mce.editor.delete", 214, 66, this::delete).icon(Icon.TRASH);
        button("gui.done", width - 70, 60, this::onClose);
        home = button("mce.editor.home.back", 282, 96, () -> HomeScreen.open(session))
                .icon(Icon.STAR);
        copy = button("mce.editor.copy", 380, Math.min(66, width - 74 - 380), this::startCopy)
                .icon(Icon.COPY);
        copy.visible = Kinds.copied(KINDS[tab]);
        Runnable map = () -> minecraft.setScreen(new StoryScreen(this, session, locale));
        addRenderableWidget(
                        new UiButton(Component.translatable("mce.editor.map"), width - 238, height - 47, 66, 18, map))
                .icon(Icon.CHOICE);
        addRenderableWidget(MenuEditor.entry(this, width - 307, height - 47));
        String looked = find == null ? "" : find.getValue();
        find = new UiField(font, width - 168, height - 46, 158, 16);
        find.setHint(Component.translatable("mce.editor.find").withColor(Ui.off()));
        find.setValue(looked);
        find.setResponder(x -> {
            selected = -1;
            scroll = 0;
        });
        addRenderableWidget(find);
        if (naming == null) return;
        for (var w : children()) if (w instanceof AbstractWidget a) a.active = false;
        naming.put(this::addRenderableWidget, font, width, height);
    }

    private void turnTo(int t) {
        tab = t;
        selected = -1;
        scroll = 0;
        copy.visible = Kinds.copied(KINDS[t]);
        for (int k = 0; k < tabs.length; k++) tabs[k].picked(k == t);
    }

    private UiButton button(String text, int x, int w, Runnable does) {
        return addRenderableWidget(new UiButton(Component.translatable(text), x, height - 26, w, 18, does));
    }

    private List<JsonObject> docs() {
        return docs(KINDS[tab]);
    }

    /** What is in the tabs now, till the list or the words that are looked for change. */
    private final Map<String, List<JsonObject>> shown = new HashMap<>();

    private String sought = "";

    private List<JsonObject> docs(String kind) {
        String want = find.getValue().strip().toLowerCase(Locale.ROOT);
        if (!want.equals(sought)) shown.clear();
        sought = want;
        return list == null ? List.of() : shown.computeIfAbsent(kind, k -> docs(k, want));
    }

    /**
     * The documents of a kind that have what is looked for in the id or the name: first those of this world, then
     * story by story, in the order of their names.
     */
    private List<JsonObject> docs(String kind, String want) {
        List<JsonObject> out = new ArrayList<>();
        JsonArray a = list.getAsJsonObject("kinds").getAsJsonArray(kind);
        if (a != null)
            for (JsonElement e : a) {
                JsonObject d = e.getAsJsonObject();
                String name = d.get("id").getAsString() + " " + Kinds.label(d);
                if (name.toLowerCase(Locale.ROOT).contains(want)) out.add(d);
            }
        Collator order = Collator.getInstance(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-')));
        out.sort(Comparator.comparing((JsonObject d) -> !EditorKnown.own(d))
                .thenComparing(d -> d.get("id").getAsString().split(":")[0])
                .thenComparing(DocWords::of, order));
        return out;
    }

    /** What to say when there is nothing to show: where else it is, or how to begin. */
    private Component nothing() {
        if (find.getValue().isBlank()) return Component.translatable("mce.editor.empty");
        StringBuilder where = new StringBuilder();
        for (String k : KINDS) {
            int n = docs(k).size();
            if (n > 0)
                where.append(where.isEmpty() ? "" : ", ")
                        .append(Component.translatable("mce.editor.kind." + k).getString())
                        .append(" (" + n + ")");
        }
        return where.isEmpty()
                ? Component.translatable("mce.editor.find.none")
                : Component.translatable("mce.editor.find.other", where.toString());
    }

    private void onList(JsonObject l) {
        list = l;
        shown.clear();
        locale = l.get("locale").getAsString();
    }

    private void onDoc(JsonObject d) {
        DocTree tree = DocTree.from(d);
        if (copying) {
            copying = false;
            minecraft.setScreen(
                    new LikenessScreen(this, session, tree, d.get("locale").getAsString()));
            return;
        }
        show(tree, d.get("locale").getAsString());
    }

    private void show(DocTree tree, String locale) {
        message = "";
        Opened.show(this, session, tree, locale);
    }

    /** The same with other people, at another place or with other words (D124). */
    private void startCopy() {
        String id = selectedId();
        if (id == null) return;
        copying = true;
        session.request("open", KINDS[tab], id);
    }

    private String selectedId() {
        List<JsonObject> docs = docs();
        return selected >= 0 && selected < docs.size()
                ? docs.get(selected).get("id").getAsString()
                : null;
    }

    private void open() {
        String id = selectedId();
        copying = false;
        if (id != null) session.request("open", KINDS[tab], id);
    }

    private void act(String action) {
        String id = selectedId();
        if (id == null) return;
        session.request(action, KINDS[tab], id);
        if (action.equals("play")) onClose(); // step back and watch it run
    }

    private String storyName() {
        if (session.story != null) return session.story;
        boolean none = list == null || list.getAsJsonArray("namespaces").isEmpty();
        return none ? "story" : list.getAsJsonArray("namespaces").get(0).getAsString();
    }

    private void startNew() {
        String ns = storyName();
        String kind = KINDS[tab];
        if (kind.equals("variables") || kind.equals("project")) { // one file per story
            String id = ns + ":" + kind;
            if (session.known.has(kind, id)) session.request("open", kind, id);
            else minecraft.setScreen(new DocumentScreen(this, session, Templates.fresh(kind, id), locale));
            return;
        }
        if (kind.equals("trigger"))
            minecraft.setScreen(new WhenScreen(this, (when, does, name) -> ask(kind, name, when, does)));
        else {
            String usual = "mce.editor.home.name." + kind;
            ask(kind, I18n.get(I18n.exists(usual) ? usual : "mce.editor.one." + kind), "", "");
        }
    }

    private void ask(String kind, String called, String when, String does) {
        naming = new NameCard(
                I18n.get("mce.editor.one." + kind),
                called,
                storyName(),
                session,
                (id, name) -> {
                    naming = null;
                    DocTree made = Templates.fresh(kind, id);
                    if (!when.isEmpty()) WhenScreen.put(made, when, does, session.known);
                    made.call(name);
                    SpotEdit.first(session, made, () -> show(made, locale));
                },
                () -> {
                    naming = null;
                    rebuildWidgets();
                });
        rebuildWidgets();
    }

    /** The file is gone for good, so it takes two clicks. */
    private void delete() {
        String id = selectedId();
        if (id == null) return;
        if (id.equals(leaving)) {
            leaving = null;
            act("delete");
            return;
        }
        leaving = id;
        message = I18n.get("mce.editor.delete_sure", session.known.called(KINDS[tab], id));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (naming != null) return naming.key(key) || super.keyPressed(key, scan, mods);
        if (key == GLFW.GLFW_KEY_F && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            setFocused(find);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && !find.getValue().isEmpty()) {
            find.setValue(""); // the first Esc only shows everything again
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP) {
            int n = docs().size(), rows = (height - 52 - 34) / ROW;
            if (n == 0) return true;
            selected = Math.floorMod(selected + (key == GLFW.GLFW_KEY_DOWN ? 1 : selected < 0 ? 0 : -1), n);
            scroll = Math.max(Math.min(scroll, selected), selected - rows + 1);
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && selectedId() != null) {
            open();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button) || naming != null) return true;
        leaving = null;
        setFocused(null);
        int top = 34;
        if (mx >= 10 && mx < width - 10 && my >= top && my < height - 52) {
            int row = (int) ((my - top) / ROW) + scroll;
            if (row < docs().size()) {
                if (row == selected) {
                    open(); // second click opens
                } else {
                    selected = row;
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, docs().size() - 1), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int top = 34;
        Ui.panel(g, 8, top - 4, width - 8, height - 50);
        List<JsonObject> docs = docs();
        if (list == null) {
            g.drawString(font, Component.translatable("mce.editor.loading"), 14, top + 2, Ui.muted());
        } else if (docs.isEmpty()) {
            g.drawString(font, nothing(), 14, top + 2, Ui.muted());
        }
        int y = top;
        for (int i = scroll; i < docs.size() && y < height - 52 - ROW; i++) {
            JsonObject d = docs.get(i);
            if (i == selected) g.fill(10, y - 1, width - 10, y + ROW - 1, Ui.picked());
            boolean ws = EditorKnown.own(d);
            long errors = d.get("errors").getAsLong();
            String id = d.get("id").getAsString();
            Kinds.icon(KINDS[tab]).draw(g, 14, y, errors > 0 ? Ui.red() : Ui.gold());
            String name = Ui.fit(font, DocWords.of(d), width / 2 - 20);
            String ns = ResourceLocation.parse(id).getNamespace(), of = ns.equals("mce") ? "" : session.names.words(ns);
            g.drawString(font, name, 28, y + 1, errors > 0 ? Ui.red() : Ui.text());
            g.drawString(font, Ui.fit(font, of, width / 4), 40 + font.width(name), y + 1, Ui.off());
            long notes = d.get("notes").getAsLong();
            String tag = Component.translatable(ws ? "mce.editor.in_world" : "mce.editor.in_pack")
                    .getString();
            if (errors > 0)
                tag += "  "
                        + Component.translatable("mce.editor.errors", errors).getString();
            else if (notes > 0)
                tag += "  " + Component.translatable("mce.editor.notes", notes).getString();
            g.drawString(font, tag, width - 14 - font.width(tag), y + 1, Ui.muted());
            y += ROW;
        }
        String about = Component.translatable("mce.editor.about." + KINDS[tab]).getString();
        g.drawString(
                font,
                font.plainSubstrByWidth(message.isEmpty() ? about : message, width - 324),
                10,
                height - 42,
                message.isEmpty() ? Ui.soft() : Ui.gold());
        if (naming == null) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        naming.back(g, font);
        for (var w : renderables) if (w instanceof AbstractWidget a && a.active) a.render(g, mx, my, partial);
        g.pose().popPose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
