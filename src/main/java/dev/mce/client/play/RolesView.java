package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The window of characters (D257), and whether there is one to open. */
public final class RolesView extends PlayView {
    private static int any;
    private static boolean news;

    private final PlayTools tools;
    private final HouseStage stage;
    private final KeyMapping key;
    private JsonObject now;
    private HouseScreen screen;

    RolesView(PlayTools tools, KeyMapping key) {
        this.tools = tools;
        this.key = key;
        stage = new HouseStage(tools);
    }

    /** The player has characters to look at. */
    public static boolean any() {
        return any > 0;
    }

    /** One of them can learn something. */
    public static boolean fresh() {
        return any > 0 && news;
    }

    public static void ask() {
        send("roles_open", new JsonObject());
    }

    @Override
    void on(JsonObject o) {
        if (o.has("any")) {
            any = o.get("any").getAsInt();
            news = o.get("news").getAsBoolean();
        } else if (screen != null) screen.news(o.getAsJsonArray("list"));
        else now = o;
    }

    @Override
    void off(JsonObject o) {
        now = null;
        if (screen != null) screen.onClose();
        screen = null;
    }

    @Override
    void reset() {
        any = 0;
        now = null;
        screen = null;
        stage.shut();
    }

    boolean busy() {
        return stage.busy();
    }

    @Override
    void placed(CameraPlacedEvent e) {
        stage.step();
        stage.camera(e);
    }

    @Override
    boolean instead() {
        return stage.on();
    }

    @Override
    void world(RenderLevelStageEvent e) {
        stage.render(e);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        stage.fov(e);
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        stage.fog(e);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        stage.veil(g);
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (screen != null && Minecraft.getInstance().screen != screen) screen = null;
        while (key.consumeClick()) if (free && any()) ask();
        if (now == null || !free) return;
        stage.open(now.getAsJsonArray("list"), now.has("at") ? now.get("at").getAsString() : "");
        screen = new HouseScreen(stage, key, tools.text()::apply);
        now = null;
        Minecraft.getInstance().setScreen(screen);
    }
}
