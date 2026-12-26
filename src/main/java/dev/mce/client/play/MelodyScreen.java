package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.ui.Painted;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** A lyre of eight strings: listen to the melody and play it again, with the mouse or the keys 1 to 8. */
final class MelodyScreen extends RiddleScreen {
    private static final int[] STEPS = {0, 2, 4, 5, 7, 9, 11, 12};
    private static final int[] COLORS = {
        0xFFE8503C, 0xFFF9902D, 0xFFFFD84A, 0xFF96D838, 0xFF3CCDA8, 0xFF4DB6F0, 0xFF9A6BF0, 0xFFEE6CC4
    };
    private static final ResourceLocation NOTE = ResourceLocation.withDefaultNamespace("textures/particle/note.png");
    /** Pixels between two strings, where the picture of the lyre begins, and from where to where the strings go. */
    private static final int GAP = 19, TOP = 28, HIGH = TOP + 23, LOW = TOP + 88;

    private record Note(int i, int born) {}

    private final List<Note> flying = new ArrayList<>();

    private final List<Integer> notes = new ArrayList<>(), played = new ArrayList<>();
    private final SoundEvent sound;
    private final int pace;
    private final float[] hits = new float[8];
    /** Ticks until the melody begins, then the note it is at; the player's turn when all is played. */
    private int wait = 24, at;

    static MelodyScreen of(JsonObject o) {
        List<Integer> notes = new ArrayList<>();
        o.getAsJsonArray("notes").forEach(n -> notes.add(n.getAsInt() - 1));
        ResourceLocation s =
                o.has("sound") ? ResourceLocation.tryParse(o.get("sound").getAsString()) : null;
        return new MelodyScreen(
                notes,
                s == null ? SoundEvents.NOTE_BLOCK_HARP.value() : SoundEvent.createVariableRangeEvent(s),
                o.has("pace") ? o.get("pace").getAsInt() : 9,
                o.has("tries") ? o.get("tries").getAsInt() : 0);
    }

    private MelodyScreen(List<Integer> notes, SoundEvent sound, int pace, int tries) {
        super("melody", tries);
        this.notes.addAll(notes);
        this.sound = sound;
        this.pace = pace;
    }

    MelodyScreen(Screen back, Consumer<JsonArray> made) {
        super("melody", back, made);
        sound = SoundEvents.NOTE_BLOCK_HARP.value();
        pace = 9;
        wait = 0;
    }

    private boolean mine() {
        return made != null || at >= notes.size() && wait == 0;
    }

    @Override
    protected JsonArray take() {
        JsonArray a = new JsonArray();
        played.forEach(n -> a.add(n + 1));
        return a;
    }

    @Override
    protected void wipe() {
        played.clear();
    }

    @Override
    public void tick() {
        super.tick();
        for (int i = 0; i < 8; i++) hits[i] *= 0.88f;
        flying.removeIf(n -> age - n.born > 22);
        if (made != null || !plays()) return;
        if (wait > 0) {
            wait--;
            return;
        }
        if (at < notes.size()) {
            strike(notes.get(at++));
            wait = at < notes.size() ? pace : pace + 6;
        }
    }

    private void strike(int i) {
        hits[i] = 1;
        flying.add(new Note(i, age));
        sound(sound, (float) Math.pow(2, (STEPS[i] - 6) / 12.0), 1);
    }

    private void play(int i) {
        if (i < 0 || i > 7 || !mine() || !plays()) return;
        strike(i);
        if (made != null) {
            if (played.size() < 32) played.add(i);
            return;
        }
        played.add(i);
        if (notes.get(played.size() - 1) != i) {
            played.clear();
            sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f, 1);
            if (!miss()) {
                at = 0;
                wait = 30;
            }
        } else if (played.size() == notes.size()) {
            solve();
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1);
        }
    }

    private int at(double x) {
        return Mth.floor((x - width / 2.0) / (GAP * Painted.zoom(height)) + 4);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if (y > 44 && y < height - 40) play(at(x));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_8) {
            play(key - GLFW.GLFW_KEY_1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    protected String hint() {
        return mine() ? super.hint() : "mce.melody.listen";
    }

    private static int x(int i) {
        return Math.round((i - 3.5f) * GAP);
    }

    @Override
    protected void scene(Painted s, float partial) {
        float now = age + partial;
        s.wall("stone_bricks", -8, 152, 0.62f);
        s.wall("dark_oak_planks", 150, Painted.TALL, 0.95f);
        s.part("edge", -s.half, 148, 0, 0, s.half * 2, 5, 64, 5);
        candle(s, "candle", -141, 101, 32, now, 0);
        candle(s, "stub", -120, 105, 16, now, 1);
        candle(s, "candle", 113, 101, 32, now, 2);
        candle(s, "stub", 133, 105, 16, now, 3);
        s.put("lyre", -112, TOP, 224, 132, 5);
        float fire = Painted.fire(now, 0);
        s.dark(0, 92, 0.86f * fire);
        for (int k = -1; k <= 1; k += 2) s.glow(k * 128, 100, 80, 70, 0xFF9838, 0.34f * Painted.fire(now, k + 1));
        for (int i = 0; i < 8; i++)
            if (hits[i] > 0.03f) s.glow(x(i), (HIGH + LOW) / 2f, 15, 48, COLORS[i], hits[i] * 0.75f);
        if (won()) s.glow(0, 90, 150, 100, 0xFFD890, Math.min(1, (over + partial) / 10) * 0.35f);
    }

    /** x, y is the corner of a picture 26 x 60; the wax is {@code tall} pixels high. */
    private static void candle(Painted s, String name, int x, int y, int tall, float now, int which) {
        s.put(name, x, y - 4, 26, 60, 3);
        int step = Math.floorMod((int) (now / 4) + which * 3, 4), fy = y - 4 + 50 - tall - 22;
        s.glow(x + 13, fy + 14, 26, 26, 0xFFA040, 0.5f * Painted.fire(now, which));
        s.part("flame", x + 6, fy, step * 14, 0, 14, 22, 56, 22);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        float k = Painted.zoom(height), now = age + partial;
        int hot = mine() && plays() && my > 44 && my < height - 40 ? at(mx) : -1;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2f, 0, 0);
        pose.scale(k, k, 1);
        for (int i = 0; i < 8; i++) string(g, i, i == hot, now);
        RenderSystem.enableBlend();
        for (Note n : flying) {
            float t = (age - n.born + partial) / 22;
            note(g, n.i, x(n.i) - 4 + Mth.sin(t * 5 + n.i) * 4, HIGH - 14 - t * 24, 1 - t * t);
        }
        progress(g);
        pose.popPose();
    }

    /** A string swings the wider, the harder it was struck. */
    private void string(GuiGraphics g, int i, boolean hot, float now) {
        int x = x(i),
                pale = i < 3 ? 0xFFD9A860 : 0xFFE4DCC4,
                color = Ui.mix(hot ? 0xFFFFFFFF : pale, COLORS[i], Math.min(1, hits[i] * 1.4f));
        for (int y = HIGH; y < LOW; y++) {
            float bend = Mth.sin((y - HIGH) / (float) (LOW - HIGH) * Mth.PI) * hits[i] * 3.4f;
            int at = x + Math.round(bend * Mth.sin(now * 2.6f + i));
            if (bend > 0.8f) // where it was a moment ago
            g.fill(
                        x + Math.round(bend * Mth.sin(now * 2.6f + i - 1.3f)),
                        y,
                        x + 1 + Math.round(bend * Mth.sin(now * 2.6f + i - 1.3f)),
                        y + 1,
                        Ui.fade(color, 0.4f));
            g.fill(at + 2, y, at + 3, y + 1, 0x48000000);
            if (i < 3) g.fill(at + 1, y, at + 2, y + 1, Ui.mix(color, 0xFF000000, 0.45f));
            g.fill(at, y, at + 1, y + 1, color);
        }
        g.pose().pushPose();
        g.pose().translate(x + 0.5f, TOP - 2, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.drawCenteredString(font, String.valueOf(i + 1), 0, 0, hot ? 0xFFFFFFFF : 0xFFC8B48C);
        g.pose().popPose();
    }

    /** How much of it is played: a note for each, on the wood. */
    private void progress(GuiGraphics g) {
        int n = made != null ? played.size() : notes.size();
        float gap = Math.min(11, 118f / Math.max(1, n));
        for (int i = 0; i < n; i++) {
            float x = (i - (n - 1) / 2f) * gap - 4;
            if (i < played.size()) note(g, played.get(i), x, TOP + 108, 1);
            else note(g, -1, x, TOP + 108, 0.6f);
        }
    }

    private static void note(GuiGraphics g, int i, float x, float y, float alpha) {
        int color = i < 0 ? 0xFF1A0C06 : Ui.mix(COLORS[i], -1, 0.2f);
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
        g.blit(NOTE, Math.round(x), Math.round(y), 0, 0, 8, 8, 8, 8);
        g.setColor(1, 1, 1, 1);
    }
}
