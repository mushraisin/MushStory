package dev.mce.editor;

import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/**
 * What can be done in the open editor window (D40): F1 or the mark in the corner opens a card with
 * keys, the next key or click closes it. The lines are translations, "keys|what they do", numbered from 1.
 */
final class Help {
    private static final String MARK = "F1";
    private static final int LINE = 15, PAD = 12, GAP = 10;

    /** The bin left of the mark, in the windows of a document. */
    private static final int BIN = 16;

    private final EditorSession session;
    private Screen open;

    Help(EditorSession session) {
        this.session = session;
    }

    /** The document a window is for, or null. */
    private static DocTree tree(Screen s) {
        return switch (s) {
            case DocumentScreen d -> d.tree;
            case GraphScreen g -> g.tree;
            case TalkScreen t -> t.tree;
            case StageScreen t -> t.tree;
            case null, default -> null;
        };
    }

    /** The name of the help of a window, or null if the window is not ours. */
    private static String topic(Screen s) {
        return switch (s) {
            case BrowserScreen b -> "browser";
            case DocumentScreen d -> "document";
            case PartScreen p -> "part";
            case StudioScreen t -> "studio";
            case PersonScreen p -> "person";
            case FaceScreen f -> "face";
            case GraphScreen g -> "graph";
            case TalkScreen t -> "talk";
            case TimelineScreen t -> t.posing() ? "joints" : "time";
            case PoseScreen p -> "pose";
            case EffectScreen e -> "effect";
            case StoryScreen m -> "map";
            case LookScreen l -> "look";
            case MenuEditor m -> m.bare() ? null : "menu";
            case null, default -> null;
        };
    }

    /** The room the mark takes in the upper right corner. */
    static int room(Font font) {
        return BIN + words(font);
    }

    private static int words(Font font) {
        return Ui.capWidth(font, MARK) + 4 + font.width(Component.translatable("mce.editor.help"));
    }

    /** Where there is little room only the key is shown. */
    static int room(Font font, Screen s) {
        return (tree(s) == null ? 0 : BIN) + (brief(s) ? Ui.capWidth(font, MARK) : words(font));
    }

    private static boolean brief(Screen s) {
        return s instanceof TopBar.On || s instanceof BrowserScreen && s.width < 560 || s instanceof TimelineScreen t && !t.posing();
    }

    private static int markY(Screen s) {
        if (s instanceof TopBar.On) return 4;
        if (s instanceof MenuEditor) return s.height - 42; // above is the menu itself
        return s instanceof BrowserScreen
                ? 13
                : s instanceof PersonScreen
                                || s instanceof FaceScreen
                                || s instanceof PoseScreen
                                || s instanceof EffectScreen
                                || s instanceof LookScreen
                        ? 10
                        : s instanceof TimelineScreen t && !t.posing() ? 4 : 7;
    }

    void onKey(ScreenEvent.KeyPressed.Pre e) {
        if (topic(e.getScreen()) == null) return;
        boolean shown = open == e.getScreen();
        if (!shown && e.getKeyCode() != GLFW.GLFW_KEY_F1) return;
        open = shown ? null : e.getScreen();
        e.setCanceled(true);
    }

    void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        Screen s = e.getScreen();
        if (topic(s) == null) return;
        Font font = Minecraft.getInstance().font;
        int y = markY(s);
        boolean mark = e.getMouseX() >= s.width - 12 - room(font, s)
                && e.getMouseX() < s.width - 8
                && e.getMouseY() >= y - 3
                && e.getMouseY() < y + 12;
        boolean bin = mark && tree(s) != null && e.getMouseX() < s.width - 12 - room(font, s) + BIN;
        if (open == s) open = null;
        else if (bin) session.erase.ask(s, tree(s));
        else if (mark) open = s;
        else return;
        e.setCanceled(true);
    }

    void render(ScreenEvent.Render.Post e) {
        Screen s = e.getScreen();
        String topic = topic(s);
        if (topic == null || s instanceof Veil.Of v && !v.veil().open()) return;
        if (s instanceof TimelineScreen t && t.busy() && open != s) return; // the open list lies there
        if (s instanceof TalkScreen t && t.menu.visible()) return;
        GuiGraphics g = e.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 900); // over any panel
        int x = s.width - 10 - room(font, s), y = markY(s);
        if (s instanceof TimelineScreen t && t.posing())
            g.fill(x - 4, y - 5, s.width - 6, y + 13, Ui.deep(0xB0)); // over the picture
        if (tree(s) != null) {
            boolean lit = e.getMouseX() >= x - 2
                    && e.getMouseX() < x + BIN - 2
                    && e.getMouseY() >= y - 3
                    && e.getMouseY() < y + 12;
            Icon.TRASH.draw(g, x, y - 1, lit ? Ui.red() : Ui.soft());
            if (lit) g.renderTooltip(font, Component.translatable("mce.editor.delete"), e.getMouseX(), e.getMouseY());
            x += BIN;
        }
        x += Ui.chip(g, font, MARK, x, y, Ui.gold(), 1) + 4;
        if (!brief(s)) g.drawString(font, Component.translatable("mce.editor.help"), x, y, Ui.soft());
        g.pose().translate(0, 0, 10); // words lie a little higher than they are drawn
        if (open == s) card(g, font, s, topic);
        g.pose().popPose();
    }

    private static List<String[]> lines(String topic) {
        List<String[]> out = new ArrayList<>();
        for (int i = 1; I18n.exists("mce.editor.help." + topic + "." + i); i++) {
            out.add(I18n.get("mce.editor.help." + topic + "." + i).split("\\|", 2));
        }
        return out;
    }

    private static void card(GuiGraphics g, Font font, Screen s, String topic) {
        List<String[]> lines = lines(topic);
        String about = I18n.get("mce.editor.help." + topic);
        int keys = 0, words = font.width(about);
        for (String[] l : lines) keys = Math.max(keys, Ui.capWidth(font, l[0]));
        for (String[] l : lines) words = Math.max(words, keys + GAP + font.width(l[1]));
        int line = Math.min(LINE, (s.height - 8 - 2 * PAD - 34) / Math.max(1, lines.size()));
        int w = Math.min(s.width - 16, words + 2 * PAD), h = lines.size() * line + 2 * PAD + 34;
        int x = (s.width - w) / 2, y = Math.max(4, (s.height - h) / 2);
        g.fill(0, 0, s.width, s.height, Ui.deep(0x90));
        Ui.panel(g, x, y, x + w, y + h);
        g.drawString(font, about, x + PAD, y + PAD, Ui.gold());
        Ui.rule(g, x + PAD, x + w - PAD, y + PAD + 12, Ui.gold(), 0.8f);
        int at = y + PAD + 20;
        for (String[] l : lines) {
            Ui.chip(g, font, l[0], x + PAD, at, Ui.soft(), 1);
            g.drawString(font, l[1], x + PAD + keys + GAP, at, Ui.text());
            at += line;
        }
        g.drawString(font, Component.translatable("mce.editor.help.close"), x + PAD, y + h - PAD - 6, Ui.muted());
    }
}
