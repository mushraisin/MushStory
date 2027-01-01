package dev.mce.editor;

import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Asks what the new thing and its story are called; any letters will do, the id is made from them. */
final class NameCard {
    /** Gets the id of the new document and its name. */
    interface Then {
        void take(String id, String name);
    }

    private static final int W = 260, H = 118;

    private final String title;
    private final EditorSession session;
    private final Then then;
    private final Runnable cancel;
    private String name, story;
    private UiField first;
    private boolean made;
    private int x, y;

    /** @param story null when only a name is asked for */
    NameCard(String title, String name, String story, EditorSession session, Then then, Runnable cancel) {
        this.title = title;
        this.name = name;
        this.story = story == null ? null : session.names.words(story);
        this.session = session;
        this.then = then;
        this.cancel = cancel;
    }

    void put(Consumer<AbstractWidget> to, Font font, int width, int height) {
        x = (width - W) / 2;
        y = (height - high()) / 2;
        UiField field = field(font, y + 36, name, s -> name = s);
        to.accept(field);
        if (story != null) to.accept(field(font, y + 66, story, s -> story = s));
        to.accept(new UiButton(
                        Component.translatable(story == null ? "mce.editor.home.call" : "mce.editor.home.make"),
                        x + 10,
                        y + high() - 26,
                        150,
                        18,
                        this::make)
                .primary());
        to.accept(new UiButton(Component.translatable("gui.cancel"), x + 164, y + high() - 26, W - 174, 18, cancel));
        field.moveCursorToEnd(false);
        field.setHighlightPos(0); // typing replaces the name that is offered
        first = field;
    }

    /** One types right away; the button that opened this has the focus until the click is over. */
    void tick(Screen screen) {
        if (first != null) screen.setFocused(first);
        first = null;
    }

    private int high() {
        return story == null ? H - 30 : H;
    }

    private UiField field(Font font, int y, String now, Consumer<String> to) {
        UiField f = new UiField(font, x + 10, y, W - 20, 16);
        f.setMaxLength(60);
        f.setValue(now);
        f.setResponder(to);
        return f;
    }

    /** The id made of the names, with a number if there is one like it. */
    static String id(String name, String story, Suggest.Known known) {
        String in = NewVariable.id(story.replace(':', ' '), "x"), made = NewVariable.id(name.replace(':', ' '), "x");
        String ns = in == null ? "mystory" : in.substring(2), path = made == null ? "new" : made.substring(2);
        String id = ns + ":" + path;
        for (int n = 2; taken(id, known); n++) id = ns + ":" + path + "_" + n;
        return id;
    }

    /** One name for a whole recipe, so no kind may have it yet. */
    private static boolean taken(String id, Suggest.Known known) {
        for (String kind : Kinds.ALL)
            if (known.of(kind).stream().anyMatch(o -> o.value().equals(id))) return true;
        return false;
    }

    /** Whether it was taken and not left. */
    boolean made() {
        return made;
    }

    private void make() {
        made = true;
        if (story == null) {
            then.take("", name.strip());
            return;
        }
        String id = id(name, session.names.find(story.strip()), session.known);
        session.names.call(id.substring(0, id.indexOf(':')), story.strip());
        then.take(id, name.strip());
    }

    boolean key(int code) {
        if (code == GLFW.GLFW_KEY_ESCAPE) cancel.run();
        else if (code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER) make();
        else return false;
        return true;
    }

    void back(GuiGraphics g, Font font) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.deep(0xA0));
        Ui.panel(g, x, y, x + W, y + high());
        Ui.panel(g, x, y, x + W, y + high()); // twice: no text may show through
        g.drawString(font, Ui.fit(font, title, W - 20), x + 10, y + 8, Ui.gold());
        g.drawString(font, I18n.get("mce.editor.home.name"), x + 11, y + 25, Ui.soft());
        if (story != null) g.drawString(font, I18n.get("mce.editor.home.story"), x + 11, y + 55, Ui.soft());
    }
}
