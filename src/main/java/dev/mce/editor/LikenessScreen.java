package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Asks what is different in a copy (D124): who plays, where it is, and whether they say the same. */
final class LikenessScreen extends Screen {
    private static final String HERE = "@here";
    private static final int W = 440, CARD = 84, TALL = 118;

    /** Somebody of the old one and who takes their place. */
    private static final class Role {
        final String was;
        final WhoDoll doll = new WhoDoll();
        String now, tried;
        int x, y;

        Role(String was) {
            this.was = now = was;
        }
    }

    private final Screen back;
    private final EditorSession session;
    private final DocTree from;
    private final String locale;
    private final List<Role> roles = new ArrayList<>();
    private final Map<String, String> places = new LinkedHashMap<>();
    private final SuggestBox box = new SuggestBox();
    private boolean said = true;
    private String name, story;
    private int left, top, high, wide;

    LikenessScreen(Screen back, EditorSession session, DocTree from, String locale) {
        super(Component.translatable("mce.editor.like"));
        this.back = back;
        this.session = session;
        this.from = from;
        this.locale = locale;
        Likeness.people(
                        from.doc,
                        session.known.of("npc").stream()
                                .map(Suggest.Option::value)
                                .toList())
                .forEach(id -> roles.add(new Role(id)));
        Likeness.places(from.doc).forEach(p -> places.put(p, p));
        name = called(from.kind, from.id) + " 2";
        story = session.story != null ? session.story : from.ns;
    }

    private String called(String kind, String id) {
        for (Suggest.Option o : session.known.of(kind))
            if (o.value().equals(id) && !o.label().isBlank()) return o.label();
        return id.substring(id.indexOf(':') + 1);
    }

    private String place(String id) {
        return id.equals(HERE) ? I18n.get("mce.editor.like.here") : called("anchor", id);
    }

    @Override
    protected void init() {
        session.listen(l -> {}, d -> {}, r -> {});
        wide = Math.min(W, width - 20);
        int people = roles.isEmpty() ? 0 : TALL + 22, where = places.isEmpty() ? 0 : 34;
        high = 62 + people + where + 42;
        left = (width - wide) / 2;
        top = Math.max(4, (height - high) / 2);
        int half = (wide - 30) / 2, y = top + 36;
        UiField first = field(left + 10, y, half, name, s -> name = s);
        field(left + 20 + half, y, half, story, s -> story = s);
        y += 26;
        if (!roles.isEmpty()) {
            int step = Math.min(CARD + 6, (wide - 20 - CARD) / Math.max(1, roles.size() - 1)),
                    x = left + (wide - CARD - step * (roles.size() - 1)) / 2;
            for (Role r : roles) {
                r.x = x;
                r.y = y + 12;
                x += step;
            }
            y += people;
        }
        if (!places.isEmpty()) {
            int each = Math.min(half, (wide - 20 - 6 * (places.size() - 1)) / places.size()), x = left + 10;
            for (String p : places.keySet()) {
                addRenderableWidget(new UiButton(
                                Component.literal(Ui.fit(font, place(places.get(p)), each - 28)),
                                x,
                                y + 12,
                                each,
                                18,
                                () -> where(p))
                        .icon(Icon.WORLD));
                x += each + 6;
            }
            y += where;
        }
        y += 12;
        addRenderableWidget(
                new UiButton(Component.translatable("mce.editor.like.said"), left + 10, y, 100, 18, () -> say(true))
                        .picked(said));
        addRenderableWidget(
                new UiButton(Component.translatable("mce.editor.like.empty"), left + 114, y, 100, 18, () -> say(false))
                        .picked(!said));
        int cancel = 80;
        addRenderableWidget(new UiButton(
                Component.translatable("gui.cancel"), left + wide - 10 - cancel, y, cancel, 18, this::onClose));
        addRenderableWidget(new UiButton(
                        Component.translatable("mce.editor.home.make"),
                        left + wide - 14 - cancel - 90,
                        y,
                        90,
                        18,
                        this::make)
                .primary());
        setInitialFocus(first);
        first.moveCursorToEnd(false);
        first.setHighlightPos(0);
    }

    private UiField field(int x, int y, int w, String now, java.util.function.Consumer<String> to) {
        UiField f = new UiField(font, x, y, w, 16);
        f.setMaxLength(60);
        f.setValue(now);
        f.setResponder(to);
        return addRenderableWidget(f);
    }

    private void say(boolean same) {
        said = same;
        rebuildWidgets();
    }

    private void where(String p) {
        List<Suggest.Option> all = new ArrayList<>(EditorText.named("anchor", session.known.of("anchor")));
        all.add(0, new Suggest.Option(HERE, I18n.get("mce.editor.like.here")));
        box.open(all, o -> {
            places.put(p, o.value());
            rebuildWidgets();
        });
    }

    private void who(Role r) {
        box.open(EditorText.named("npc", session.known.of("npc")), o -> r.now = o.value());
        box.tries(o -> r.tried = o == null ? null : o.value());
    }

    private void make() {
        String id = NameCard.id(name, story, session.known);
        Map<String, String> people = new LinkedHashMap<>(), at = new LinkedHashMap<>(places);
        roles.forEach(r -> people.put(r.was, r.now));
        String here = id.substring(id.indexOf(':') + 1).replace('/', '_');
        if (at.containsValue(HERE)) session.request("anchor", "scene", here);
        at.replaceAll((was, now) -> now.equals(HERE) ? here : now);
        Opened.show(back, session, Likeness.of(from, id, people, at, said), locale);
    }

    // --- mouse and keys ---

    private Role under(double mx, double my) {
        for (int i = roles.size() - 1; i >= 0; i--) {
            Role r = roles.get(i);
            if (mx >= r.x && mx < r.x + CARD && my >= r.y && my < r.y + TALL) return r;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (box.visible()) {
            box.click(mx, my);
            return true;
        }
        Role r = under(mx, my);
        if (r == null) return super.mouseClicked(mx, my, button);
        who(r);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return box.scroll(mx, my, dy > 0 ? -1 : 1);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return box.visible() ? box.type(c) : super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (box.visible()) return box.key(key);
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            make();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // --- picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        super.renderBackground(g, mx, my, partial);
        Ui.panel(g, left, top, left + wide, top + high);
        Ui.panel(g, left, top, left + wide, top + high); // twice: the world is too near behind it
        g.drawString(
                font,
                Ui.fit(font, I18n.get("mce.editor.like.of", called(from.kind, from.id)), wide - 20),
                left + 10,
                top + 8,
                Ui.gold());
        int half = (wide - 30) / 2;
        g.drawString(font, I18n.get("mce.editor.home.name"), left + 11, top + 25, Ui.soft());
        g.drawString(font, I18n.get("mce.editor.home.story"), left + 21 + half, top + 25, Ui.soft());
        if (!roles.isEmpty())
            g.drawString(font, I18n.get("mce.editor.like.who"), left + 11, roles.getFirst().y - 11, Ui.soft());
        if (!places.isEmpty())
            g.drawString(font, I18n.get("mce.editor.like.where"), left + 11, top + high - 42 - 34 + 1, Ui.soft());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        Role over = box.visible() ? null : under(mx, my);
        for (Role r : roles) card(g, r, r == over || r.tried != null);
        box.render(g, font, mx, my, width - 6, height - 30);
    }

    private void card(GuiGraphics g, Role r, boolean lit) {
        String who = r.tried != null ? r.tried : r.now;
        boolean other = !who.equals(r.was);
        int x1 = r.x + CARD, y1 = r.y + TALL, edge = lit ? Ui.gold() : other ? Ui.blue() : Ui.off();
        g.fill(r.x, r.y, x1, y1, Ui.deep(0x70));
        g.renderOutline(r.x, r.y, CARD, TALL, edge);
        r.doll.of(who);
        r.doll.figure.layout(r.x + 2, r.y + 2, x1 - 2, y1 - 24);
        r.doll.render(g);
        String name = Ui.fit(font, called("npc", who), CARD - 8);
        g.drawString(font, name, r.x + (CARD - font.width(name)) / 2, y1 - 21, other ? Ui.gold() : Ui.text());
        String was = Ui.fit(
                font,
                other ? I18n.get("mce.editor.like.was", called("npc", r.was)) : I18n.get("mce.editor.like.same"),
                CARD - 8);
        g.drawString(font, was, r.x + (CARD - font.width(was)) / 2, y1 - 11, Ui.muted());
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
