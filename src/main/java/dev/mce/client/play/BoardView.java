package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.CameraPlacedEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The board of clues (D85): opens when the story says and with its key. */
final class BoardView extends PlayView {
    private final PlayTools tools;
    private final ClueBook book;
    private final KeyMapping key;
    private final KeyHints hints;
    private JsonObject now;
    /** The wall the author has built, or null. */
    private JsonObject corner;

    private boolean open;
    private BoardScreen screen;
    private final BoardStage stage;

    BoardView(PlayTools tools, ClueBook book, KeyMapping key, KeyHints hints) {
        this.tools = tools;
        this.book = book;
        stage = new BoardStage(tools, book);
        this.key = key;
        this.hints = hints;
    }

    @Override
    void on(JsonObject o) {
        now = o;
        if (o.has("open") && o.get("open").getAsBoolean()) corner = null;
        if (o.has("corner"))
            corner = JsonParser.parseString(o.get("corner").getAsString()).getAsJsonObject();
        stage.corner(corner);
        if (screen != null) screen.news(o);
        open |= o.get("open").getAsBoolean();
        if (o.get("solved").getAsBoolean()) now = null;
    }

    @Override
    void off(JsonObject o) {
        now = null;
        if (screen != null) screen.finish();
        screen = null;
    }

    @Override
    void reset() {
        now = null;
        open = false;
        screen = null;
        stage.shut();
    }

    /** The picture belongs to it. */
    boolean busy() {
        return stage.busy();
    }

    String describe() {
        return stage.describe();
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
        while (key.consumeClick()) open = now != null;
        if (screen != null && Minecraft.getInstance().screen != screen) screen = null;
        if (!open || !free || now == null) return;
        open = false;
        screen = new BoardScreen(
                now, now.has("title") ? tools.text().apply(now.get("title").getAsString()) : "", book, stage);
        Minecraft.getInstance().setScreen(screen);
        hints.show(key, "mce.play.board");
    }
}
