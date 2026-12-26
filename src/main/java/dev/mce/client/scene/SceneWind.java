package dev.mce.client.scene;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mce.client.SceneNowEvent;
import dev.mce.client.SceneTrialEvent;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.ScenePayloads.How;
import dev.mce.runtime.net.ScenePayloads.Wind;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * An author goes through a scene (D189): some seconds back and on, stand still, from the beginning; for a moment after
 * it, once more or back to before it. Says which keys do it. It belongs to the editor (D191): only a scene started there
 * can be wound, any other shows nothing of this and leaves the keys alone, until the author switches it on for all.
 */
public final class SceneWind {
    /** How long the words stay in ticks: when a scene begins or a key was used, and after a scene. */
    private static final int SHOWN = 80, AFTER = 160;

    private static final int FADE = 10, APART = 12;

    private final KeyMapping back = key("scene_back", GLFW.GLFW_KEY_LEFT), on = key("scene_on", GLFW.GLFW_KEY_RIGHT);
    private final KeyMapping hold = key("scene_hold", GLFW.GLFW_KEY_DOWN), again = key("scene_again", GLFW.GLFW_KEY_UP);
    private BooleanSupplier always = () -> false;
    private int shown, after;
    /** The scene the editor has started last. */
    private String tried;

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.mce." + name, InputConstants.Type.KEYSYM, key, "key.categories.mce");
    }

    /** @param always whether this author winds every scene @param change switches it */
    public void listen(IEventBus modBus, ClientScenes scenes, BooleanSupplier always, Consumer<Boolean> change) {
        this.always = always;
        NeoForge.EVENT_BUS.addListener(SceneTrialEvent.class, e -> tried = e.scene());
        NeoForge.EVENT_BUS.addListener(SceneTrialEvent.Always.class, e -> {
            if (e.change()) change.accept(e.on());
            e.answer(always.getAsBoolean());
        });
        NeoForge.EVENT_BUS.addListener(SceneNowEvent.class, e -> scenes.current()
                .filter(s -> s.held && s.instance >= 0 && may())
                .ifPresent(s -> e.answer(s.sceneId, (int) s.time(0))));
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> List.of(back, on, hold, again).forEach(e::register));
    }

    private boolean may() {
        var p = Minecraft.getInstance().player;
        return p != null && p.hasPermissions(2) && (tried != null || always.getAsBoolean());
    }

    void begins(String scene) {
        if (!scene.equals(tried)) tried = null;
        shown = Math.max(shown, SHOWN);
        after = 0;
    }

    void over() {
        after = AFTER;
        shown = 0;
    }

    public void reset() {
        tried = null;
        shown = after = 0;
    }

    public void tick(ClientScenes scenes) {
        boolean plays = scenes.playing() && scenes.current().orElseThrow().instance >= 0;
        if (shown > 0) shown--;
        if (after > 0 && Minecraft.getInstance().screen == null) { // the author may be changing it meanwhile
            if (--after == 0) tried = null;
        }
        boolean free = may() && Minecraft.getInstance().screen == null && (plays || after > 0);
        press(back, How.BACK, free);
        press(again, How.AGAIN, free);
        press(on, How.ON, free && plays);
        press(hold, How.HOLD, free && plays);
    }

    private void press(KeyMapping key, How how, boolean free) {
        boolean any = false;
        while (key.consumeClick()) any = true;
        if (!any || !free) return;
        shown = SHOWN;
        after = 0;
        PacketDistributor.sendToServer(new Wind(how));
    }

    /** In the black at the top; {@code bar} is how tall it is. */
    void render(GuiGraphics g, ScenePlayback s, int bar, double time) {
        if (s.instance < 0 || !s.held && shown == 0 || !may()) return;
        float a = s.held ? 1 : Math.min(1, shown / (float) FADE);
        Font font = Minecraft.getInstance().font;
        int y = bar > font.lineHeight + 8 ? (bar - Ui.INK) / 2 : 8, x = 12;
        x += Keys.draw(g, font, back, x, y, a) + 3;
        x += Keys.draw(g, font, on, x, y, a) + 5;
        x = words(g, font, I18n.get(s.held ? "mce.scene.wind.second" : "mce.scene.wind.seconds"), x, y, a);
        x += Keys.draw(g, font, hold, x, y, a) + 5;
        x = words(g, font, I18n.get(s.held ? "mce.scene.wind.go" : "mce.scene.wind.hold"), x, y, a);
        x += Keys.draw(g, font, again, x, y, a) + 5;
        x = words(g, font, I18n.get("mce.scene.wind.start"), x, y, a);
        KeyMapping edit = s.held ? editor() : null;
        if (edit != null) x = words(g, font, I18n.get("mce.scene.wind.edit"), x + Keys.draw(g, font, edit, x, y, a) + 5, y, a);
        g.drawString(font, clock(time) + " / " + clock(s.timeline.duration()), x, y, Ui.fade(Game.bright(), 0.6f * a));
    }

    private static KeyMapping editor() {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals("key.mce.editor")) return k;
        return null;
    }

    private static int words(GuiGraphics g, Font font, String words, int x, int y, float a) {
        g.drawString(font, words, x, y, Ui.fade(Game.bright(), 0.8f * a));
        return x + Ui.ink(font, words) + APART;
    }

    private static String clock(double ticks) {
        int s = (int) (ticks / 20);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    /** When it is over. */
    void after(GuiGraphics g) {
        if (after == 0 || !may() || Minecraft.getInstance().screen != null) return;
        float a = Math.min(1, Math.min(after, AFTER - after) / (float) FADE);
        List<Keys.Does> all = new ArrayList<>();
        all.add(new Keys.Does(again, I18n.get("mce.scene.wind.again")));
        all.add(new Keys.Does(back, I18n.get("mce.scene.wind.before")));
        if (a > 0.05f) Keys.row(g, Minecraft.getInstance().font, g.guiWidth() / 2, g.guiHeight() - Keys.LOW, a, all);
    }
}
