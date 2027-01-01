package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.scene.SceneText;
import dev.mce.data.model.ScreenText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;

/** Free words on the screen outside of scenes (D238). */
final class WordsView extends PlayView {
    private static final class Said {
        final String text;
        final ScreenText look;
        final int ticks;
        int age;

        Said(String text, ScreenText look, int ticks) {
            this.text = text;
            this.look = look;
            this.ticks = ticks;
        }
    }

    private final PlayTools tools;
    private final List<Said> all = new ArrayList<>();

    WordsView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        ScreenText.MAP.codec().parse(JsonOps.INSTANCE, o).result().ifPresent(look -> {
            all.removeIf(s -> s.look.at().equals(look.at())); // two at one place could not be read
            all.add(new Said(tools.text().apply(o.get("text").getAsString()), look, o.get("ticks").getAsInt()));
        });
    }

    @Override
    void off(JsonObject o) {
        all.clear();
    }

    @Override
    void reset() {
        all.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        all.forEach(s -> s.age++);
        all.removeIf(s -> s.age >= s.ticks);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        for (Said s : all)
            SceneText.draw(g, s.text, s.look, s.age + partial, s.ticks - s.age - partial, g.guiWidth(), g.guiHeight());
    }
}
