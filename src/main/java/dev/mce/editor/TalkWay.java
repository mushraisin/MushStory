package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** How a dialogue is shown: a window, a window with the camera of a film, or words while walking (D63). */
enum TalkWay {
    WINDOW(Icon.TALK),
    FILM(Icon.CAMERA),
    WALK(Icon.LEAD);

    static final int WIDTH = 130;
    private final Icon icon;

    TalkWay(Icon icon) {
        this.icon = icon;
    }

    static TalkWay of(JsonObject doc) {
        if (!(doc.get("settings") instanceof JsonObject s)) return WINDOW;
        if (s.has("presentation") && s.get("presentation").getAsString().equals("hud")) return WALK;
        return s.has("film") && s.get("film").getAsBoolean() ? FILM : WINDOW;
    }

    void put(JsonObject doc) {
        JsonObject s = doc.get("settings") instanceof JsonObject o ? o : new JsonObject();
        s.remove("presentation");
        s.remove("film");
        s.remove("autoAdvance");
        if (this == WALK) {
            s.addProperty("presentation", "hud");
            s.addProperty("autoAdvance", true); // nobody clicks while walking about
        }
        if (this == FILM) s.addProperty("film", true);
        if (s.isEmpty()) doc.remove("settings");
        else doc.add("settings", s);
    }

    /** A click goes to the next way; {@code change} remembers the document before it. */
    static UiButton button(DocTree tree, int x, int y, Consumer<Runnable> change, Runnable anew) {
        TalkWay now = of(tree.doc);
        String key = "mce.editor.talkway." + now.name().toLowerCase(java.util.Locale.ROOT);
        UiButton b = new UiButton(Component.translatable(key), x, y, WIDTH, 18, () -> {
                    change.accept(() -> values()[(now.ordinal() + 1) % values().length].put(tree.doc));
                    anew.run();
                })
                .icon(now.icon);
        b.setTooltip(Tooltip.create(Component.translatable(key + ".about")));
        return b;
    }
}
