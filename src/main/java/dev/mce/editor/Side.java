package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * The whole story at the left edge of every editor (D230): what it is made of, one click from each other, with "+" beside each
 * kind. Where there is little room only a strip of pictures is left, and the list comes over the window; the editors with a
 * picture of the world open it with their own button.
 */
final class Side {
    static final int WIDE = 142, STRIP = 20;
    private static final int LINE = 13, HEAD = 22, NARROW = 720;

    /** A window with the list at its side. */
    interface On {
        /** Leaves this window, asking about what is not saved, and does that. */
        void go(Runnable then);

        /** Kind and id of what is open here, or a word for a page. */
        default String here() {
            return "";
        }

        /** It needs the whole width: the list only comes when it is asked for. */
        default boolean whole() {
            return false;
        }

        /** A small window over it takes the mouse. */
        default boolean busy() {
            return false;
        }
    }

    /** What is made here and listed, in this order. */
    static final List<String> KINDS =
            List.of("scene", "dialogue", "npc", "quest", "trigger", "realm", "role", "folk", "panel", "note", "effect", "animation");

    private static final List<String> PAGES = List.of("stages", "rules", "theme", "menu", "state", "packs", "learn", "all");

    /** @param kind what the "+" makes or the kind of the document, @param id null for a head */
    private record Line(Icon icon, String words, String kind, String id, boolean head) {}

    private final EditorSession session;
    private final SideWays ways;
    private final Set<String> closed = new HashSet<>(Set.of("effect", "animation"));
    private boolean folded, over, picks;
    private int scroll, height;
    private List<Line> lines = List.of();
    private Screen seen;

    Side(EditorSession session) {
        this.session = session;
        this.ways = new SideWays(session, () -> over = false);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    /** How much of the left side a window leaves to the list. */
    int left(int width) {
        return width >= NARROW && !folded ? WIDE : STRIP;
    }

    private boolean docked(Screen s) {
        return !((On) s).whole() && left(s.width) == WIDE;
    }

    /** The list comes over the window or goes away. */
    void toggle() {
        over = !over;
        lines = build();
    }

    boolean over() {
        return over;
    }

    // --- what is in it ---

    private List<Line> build() {
        if (session.story == null && !session.known.stories().isEmpty()) session.story = session.known.stories().get(0);
        List<Line> out = new ArrayList<>();
        if (picks) {
            for (String ns : session.known.stories())
                out.add(new Line(Icon.FOLDER, session.names.words(ns), "story", ns, false));
            return out;
        }
        out.add(new Line(Icon.CHOICE, I18n.get("mce.editor.side.map"), "map", "map", false));
        for (String kind : KINDS) {
            List<Line> own = new ArrayList<>();
            for (Suggest.Option o : session.known.of(kind))
                if (mine(o.value()))
                    own.add(new Line(null, session.known.called(kind, o.value()), kind, o.value(), false));
            own.sort((a, b) -> a.words.compareToIgnoreCase(b.words));
            String name = I18n.get("mce.editor.side." + kind);
            out.add(new Line(Kinds.icon(kind), own.isEmpty() ? name : name + " " + own.size(), kind, null, true));
            if (!closed.contains(kind)) out.addAll(own);
        }
        out.add(new Line(null, I18n.get("mce.editor.side.game"), "", null, true));
        Icon[] icons = {Icon.PLANET, Icon.STAR, Icon.SKY, Icon.PENCIL, Icon.CHECK, Icon.SAVE, Icon.NOTE, Icon.FOLDER};
        for (int i = 0; i < PAGES.size(); i++)
            out.add(new Line(icons[i], I18n.get("mce.editor.side." + PAGES.get(i)), "page", PAGES.get(i), false));
        return out;
    }

    private boolean mine(String id) {
        return session.story != null && id.startsWith(session.story + ":");
    }

    // --- where it is ---

    private boolean on(Screen s) {
        return s instanceof On o && !o.busy() && !session.leave.open(s) && !session.erase.open(s);
    }

    private boolean shows(Screen s) {
        return docked(s) || over;
    }

    private int listed(Screen s) {
        return HEAD + LINE * lines.size() + 6;
    }

    private Line at(Screen s, double mx, double my) {
        if (mx < 0 || mx >= WIDE || my < HEAD) return null;
        int i = (int) ((my - HEAD + scroll) / LINE);
        return i < 0 || i >= lines.size() ? null : lines.get(i);
    }

    /** Where the map of the story is opened from, for a lesson; null when the list is hidden. */
    ScreenRectangle map(Screen s) {
        if (shows(s)) return new ScreenRectangle(1, HEAD - scroll, WIDE - 3, LINE - 1);
        return ((On) s).whole() ? null : new ScreenRectangle(1, 23, STRIP - 3, 16);
    }

    // --- the mouse ---

    void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        Screen s = e.getScreen();
        if (!on(s)) return;
        double mx = e.getMouseX(), my = e.getMouseY();
        On o = (On) s;
        if (!shows(s)) {
            if (o.whole() || mx >= STRIP) return;
            e.setCanceled(true);
            click();
            strip(my);
            return;
        }
        if (mx >= WIDE) {
            if (!docked(s)) {
                over = false;
                e.setCanceled(true);
            }
            return;
        }
        e.setCanceled(true);
        click();
        if (my < HEAD) {
            head(s, mx);
            return;
        }
        Line l = at(s, mx, my);
        if (l == null) return;
        if (l.head) {
            if (mx >= WIDE - 16 && !l.kind.isEmpty()) ways.make(o, l.kind);
            else if (!closed.remove(l.kind)) closed.add(l.kind);
            lines = build();
            return;
        }
        if (l.kind.equals("story")) story(o, l.id);
        else if (l.kind.equals("map")) ways.map(o);
        else if (l.kind.equals("page")) ways.page(o, l.id);
        else if (mx >= WIDE - 16) session.erase.ask(s, l.kind, l.id);
        else ways.open(o, l.kind, l.id);
    }

    private void head(Screen s, double mx) {
        if (mx >= WIDE - 18) {
            if (docked(s)) folded = true;
            else if (!((On) s).whole() && s.width >= NARROW) folded = over = false;
            else over = false;
            if (!((On) s).whole()) again(s);
            return;
        }
        picks = !picks && !session.known.stories().isEmpty();
        scroll = 0;
        lines = build();
    }

    private void story(On from, String next) {
        picks = over = false;
        if (next.equals(session.story)) return;
        from.go(() -> {
            session.story = next;
            Minecraft.getInstance().setScreen(new StoryScreen(null, session, SideWays.locale()));
        });
    }

    private static void click() {
        Minecraft.getInstance()
                .getSoundManager()
                .play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
    }

    private static void again(Screen s) {
        s.resize(Minecraft.getInstance(), s.width, s.height);
    }

    private void strip(double my) {
        int i = (int) ((my - 4) / 18);
        if (i == 0) {
            if (seen != null && seen.width >= NARROW) {
                folded = false;
                again(seen);
            } else toggle();
            return;
        }
        if (i == 1) {
            ways.map((On) seen);
            return;
        }
        if (i - 2 >= KINDS.size()) return;
        String kind = KINDS.get(i - 2);
        closed.remove(kind);
        over = true;
        lines = build();
        for (int n = 0; n < lines.size(); n++)
            if (lines.get(n).head && lines.get(n).kind.equals(kind)) scroll = Math.max(0, (n - 1) * LINE);
    }

    void onWheel(ScreenEvent.MouseScrolled.Pre e) {
        Screen s = e.getScreen();
        if (!on(s) || !shows(s) || e.getMouseX() >= WIDE) return;
        scroll -= (int) (e.getScrollDeltaY() * LINE * 2);
        e.setCanceled(true);
    }

    /** The self-tests ask for a page by its name. */
    void onAsk(dev.mce.client.SideEvent e) {
        if (!(Minecraft.getInstance().screen instanceof On from)) return;
        String[] of = e.page().split(" ");
        if (of.length == 2) {
            ways.open(from, of[0], of[1]);
            e.setCanceled(true);
            return;
        }
        if (!e.page().equals("map") && !PAGES.contains(e.page())) return;
        if (e.page().equals("map")) ways.map(from);
        else ways.page(from, e.page());
        e.setCanceled(true);
    }

    // --- drawing ---

    void render(ScreenEvent.Render.Post e) {
        Screen s = e.getScreen();
        if (!(s instanceof On o)) return;
        if (seen != s) {
            seen = s;
            over = picks = false;
            lines = build();
        } else if (Minecraft.getInstance().gui.getGuiTicks() % 10 == 0) lines = build();
        GuiGraphics g = e.getGuiGraphics();
        int mx = on(s) ? e.getMouseX() : -99, my = e.getMouseY();
        if (!shows(s)) {
            if (!o.whole()) strip(g, s, mx, my);
            return;
        }
        height = listed(s);
        scroll = Math.clamp(scroll, 0, Math.max(0, height - s.height));
        g.pose().pushPose();
        g.pose().translate(0, 0, docked(s) ? 20 : 350);
        g.fill(0, 0, WIDE - 1, s.height, 0xFF10131D);
        g.fill(WIDE - 1, 0, WIDE, s.height, Ui.line());
        g.enableScissor(0, HEAD, WIDE - 1, s.height);
        Line hot = at(s, mx, my);
        int y = HEAD - scroll;
        for (Line l : lines) {
            if (y > HEAD - LINE && y < s.height) line(g, l, y, l == hot, o.here(), mx);
            y += LINE;
        }
        g.disableScissor();
        if (height > s.height) {
            int room = s.height - HEAD, h = Math.max(14, room * room / height);
            int at = HEAD + (room - h) * scroll / Math.max(1, height - s.height);
            g.fill(WIDE - 3, at, WIDE - 1, at + h, Ui.fade(Ui.soft(), 0.5f));
        }
        top(g, mx, my);
        g.pose().popPose();
    }

    private void top(GuiGraphics g, int mx, int my) {
        g.fillGradient(0, 0, WIDE - 1, HEAD - 3, 0xFF1C2132, 0xFF141825);
        g.fill(0, HEAD - 4, WIDE - 1, HEAD - 3, 0xFF0B0D14);
        String name = session.story == null ? I18n.get("mce.editor.side.none") : session.names.words(session.story);
        boolean many = !session.known.stories().isEmpty(), hot = my < HEAD && mx >= 0 && mx < WIDE - 18;
        g.drawString(
                font(), Ui.fit(font(), name, WIDE - 40), 7, 6, many && hot ? Ui.green() : Ui.gold(), false);
        if (many) (picks ? Icon.UP : Icon.OPEN).draw(g, WIDE - 32, 5, hot ? Ui.green() : Ui.muted());
        int ink = my < HEAD && mx >= WIDE - 18 && mx < WIDE ? Ui.green() : Ui.muted();
        for (int i = 0; i < 5; i++) { // two marks to the left: it can be folded
            int out = Math.abs(i - 2);
            g.fill(WIDE - 14 + out, 6 + i, WIDE - 13 + out, 7 + i, ink);
            g.fill(WIDE - 10 + out, 6 + i, WIDE - 9 + out, 7 + i, ink);
        }
    }

    private void line(GuiGraphics g, Line l, int y, boolean hot, String here, int mx) {
        boolean end = hot && mx >= WIDE - 16;
        if (l.head) {
            g.fill(0, y, WIDE - 1, y + LINE - 1, hot ? 0x22FFFFFF : 0x10FFFFFF);
            int x = 5;
            if (l.icon != null) {
                l.icon.draw(g, x, y + 2, Ui.gold());
                x += 13;
            }
            g.drawString(font(), Ui.fit(font(), l.words, WIDE - x - 18), x, y + 2, Ui.soft(), false);
            if (!l.kind.isEmpty()) Icon.PLUS.draw(g, WIDE - 13, y + 2, end ? Ui.green() : Ui.muted());
            return;
        }
        boolean open = here.equals(l.kind + " " + l.id)
                || here.equals(l.id)
                || l.kind.equals("story") && l.id.equals(session.story);
        if (open) {
            g.fill(0, y, WIDE - 1, y + LINE - 1, Ui.fade(Ui.gold(), 0.16f));
            g.fill(0, y, 2, y + LINE - 1, Ui.gold());
        } else if (hot) g.fill(0, y, WIDE - 1, y + LINE - 1, 0x18FFFFFF);
        int x = l.icon == null ? 18 : 5;
        if (l.icon != null) {
            l.icon.draw(g, x, y + 2, hot || open ? Ui.gold() : Ui.muted());
            x += 13;
        }
        boolean goes = l.icon == null && hot;
        g.drawString(
                font(),
                Ui.fit(font(), l.words, WIDE - x - (goes ? 18 : 5)),
                x,
                y + 2,
                open ? Ui.gold() : hot ? Ui.text() : Ui.soft(),
                false);
        if (goes) Icon.TRASH.draw(g, WIDE - 13, y + 2, end ? Ui.red() : Ui.muted());
    }

    /** Only pictures: the list itself, the map and the kinds. */
    private void strip(GuiGraphics g, Screen s, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 20);
        g.fill(0, 0, STRIP - 1, s.height, 0xFF10131D);
        g.fill(STRIP - 1, 0, STRIP, s.height, Ui.line());
        String here = ((On) s).here(), told = null;
        for (int i = 0; i < KINDS.size() + 2; i++) {
            String kind = i < 2 ? "map" : KINDS.get(i - 2);
            Icon icon = i == 0 ? Icon.OPEN : i == 1 ? Icon.CHOICE : Kinds.icon(kind);
            int y = 4 + i * 18;
            boolean hot = mx >= 0 && mx < STRIP && my >= y && my < y + 18, open = i > 0 && here.startsWith(kind);
            if (open) g.fill(0, y, 2, y + 16, Ui.gold());
            icon.draw(g, 5, y + 4, hot ? Ui.green() : open ? Ui.gold() : Ui.muted());
            if (hot) told = I18n.get(i == 0 ? "mce.editor.side.list" : "mce.editor.side." + kind);
        }
        if (told != null) g.renderTooltip(font(), Component.literal(told), mx, my);
        g.pose().popPose();
    }
}
