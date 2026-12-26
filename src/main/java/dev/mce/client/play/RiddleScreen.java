package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Painted;
import dev.mce.client.ui.Ui;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

/** What the windows of riddles have in common (D86); the same window is where an author makes one by hand. */
abstract class RiddleScreen extends Screen {
    private final String part;
    /** Mistakes one may still make; 0 at the start is without an end. */
    protected int left;

    private final int most;
    protected int age;
    /** Ticks since it was solved or lost, or -1. */
    protected int over = -1;

    private String end;
    /** Not a riddle: the author makes it, and this takes it. */
    protected final Consumer<JsonArray> made;

    private final Screen back;

    RiddleScreen(String part, int tries) {
        super(Component.translatable("mce.riddle." + part));
        this.part = part;
        most = left = tries;
        made = null;
        back = null;
    }

    RiddleScreen(String part, Screen back, Consumer<JsonArray> made) {
        super(Component.translatable("mce.riddle." + part + ".make"));
        this.part = part;
        this.made = made;
        this.back = back;
        most = 0;
    }

    /** What the author has made. */
    protected JsonArray take() {
        return new JsonArray();
    }

    /** The author begins anew. */
    protected void wipe() {}

    @Override
    protected void init() {
        if (made == null) return;
        int y = height - 28;
        addRenderableWidget(
                new GameButton(Component.translatable("mce.riddle.again"), width / 2 - 104, y, 100, 20, this::wipe));
        addRenderableWidget(new GameButton(Component.translatable("gui.done"), width / 2 + 4, y, 100, 20, () -> {
                    JsonArray a = take();
                    if (!a.isEmpty()) made.accept(a);
                    onClose();
                }))
                .primary();
    }

    protected final boolean plays() {
        return over < 0;
    }

    protected final void solve() {
        if (!plays()) return;
        over = 0;
        end = "SOLVED";
    }

    /** One mistake; true when it was the last. */
    protected final boolean miss() {
        if (most == 0 || --left > 0) return false;
        over = 0;
        end = "LOST";
        return true;
    }

    protected final boolean won() {
        return "SOLVED".equals(end);
    }

    protected static void sound(SoundEvent s, float pitch, float loud) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, loud));
    }

    @Override
    public void tick() {
        age++;
        if (over >= 0 && ++over == 34) {
            send(end);
            minecraft.setScreen(back);
        }
    }

    private void send(String how) {
        JsonObject o = new JsonObject();
        o.addProperty("end", how);
        PlayView.send(part, o);
    }

    @Override
    public void onClose() {
        if (made == null) send(end != null ? end : "LEFT");
        minecraft.setScreen(back);
    }

    /** The line at the bottom. */
    protected String hint() {
        return "mce.riddle." + part + ".how";
    }

    /** What is behind the words. */
    protected abstract void scene(Painted s, float partial);

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Painted s = Painted.begin(g, part, width, height);
        scene(s, partial);
        s.end();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        Game.heading(g, font, title.getString(), width / 2, 12, Math.min(180, width / 2 - 20), Game.shine());
        if (most > 0) Game.pips(g, width / 2, 34, left, Math.min(most, 12), Game.shine(), 1);
        if (made == null) Ui.centered(g, font, I18n.get(hint()), width / 2f, height - 20, Game.calm());
    }
}
