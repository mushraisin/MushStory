package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.dialogue.LetterSounds;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.LetterSound;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** What is heard while the letters of a talk come (D216): a click turns it off, or on and plays a word of it. */
final class LetterWay {
    static final int WIDTH = 122;

    private LetterWay() {}

    static LetterSound of(JsonObject doc) {
        return doc.get("settings") instanceof JsonObject s
                        && s.get("letters") instanceof JsonPrimitive p
                ? LetterSound.named(p.getAsString())
                : LetterSound.SOFT;
    }

    static void put(JsonObject doc, LetterSound sound) {
        JsonObject s = doc.get("settings") instanceof JsonObject o ? o : new JsonObject();
        if (sound == LetterSound.SOFT) s.remove("letters");
        else s.addProperty("letters", sound.id);
        if (s.isEmpty()) doc.remove("settings");
        else doc.add("settings", s);
    }

    static UiButton button(DocTree tree, int x, int y, Consumer<Runnable> change, Runnable anew) {
        LetterSound now = of(tree.doc);
        UiButton b = new UiButton(Component.translatable("mce.editor.letters." + now.id), x, y, WIDTH, 18, () -> {
                    LetterSound next = LetterSound.values()[(now.ordinal() + 1) % LetterSound.values().length];
                    change.accept(() -> put(tree.doc, next));
                    if (next == LetterSound.SOFT) LetterSounds.sample(false);
                    anew.run();
                })
                .icon(Icon.SOUND);
        b.setTooltip(Tooltip.create(Component.translatable("mce.editor.letters.about")));
        return b;
    }
}
