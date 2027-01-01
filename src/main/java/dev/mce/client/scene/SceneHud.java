package dev.mce.client.scene;

import dev.mce.client.dialogue.Faces;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.net.ScenePayloads;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * Scene overlays drawn as one GUI layer: letterbox bars that slide in and out, fades and flashes,
 * subtitles (in the lower bar when there is one, with the speaker's face, D10) and the skip hint.
 */
public final class SceneHud {
    private static final int FACE = 20;
    private static final int PAD = 4, EDGE = 10;
    private static final int MAX_WIDTH = 340;

    private final ClientScenes scenes;
    private final StoryLocale locale;
    private final Faces faces;
    private final ControlHud controls;

    public SceneHud(ClientScenes scenes, StoryLocale locale, Faces faces) {
        this.scenes = scenes;
        this.locale = locale;
        this.faces = faces;
        this.controls = new ControlHud(locale, scenes.controls());
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        Optional<ScenePlayback> opt = scenes.current();
        if (opt.isEmpty()) {
            scenes.wind.after(g);
            return;
        }
        ScenePlayback s = opt.get();
        if (s.from != null) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        double time = s.time(partial);
        int w = g.guiWidth(), h = g.guiHeight();

        float slide = s.closing >= 0
                ? 1f - Math.min(1f, (s.closing + partial) / ClientScenes.SLIDE)
                : Math.min(1f, (s.age + partial) / ClientScenes.SLIDE);
        slide = slide * slide * (3 - 2 * slide);
        int bar = s.live ? 0 : Math.round(h * s.timeline.definition().letterbox() * slide);
        if (bar > 0) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        boolean free = false;
        if (s.closing < 0) {
            // an open dialogue box covers this spot; two texts on top of each other are unreadable
            boolean talking = net.minecraft.client.Minecraft.getInstance().screen
                    instanceof dev.mce.client.dialogue.DialogueScreen;
            free = !talking;
            if (!talking) s.timeline.subtitle(time).ifPresent(sub -> subtitle(g, s, sub, time, w, h, bar));
            // a still picture in the editor counts as paused
            if ((!s.paused || s.instance < 0) && !talking) controls.render(g, s, partial, bar);
            if (s.skippable && !s.paused && s.control < 0) skipHint(g, w, h, bar);
        }
        if (s.held && s.timeline.overlay(time) >>> 24 > 0) g.fill(0, 0, w, h, s.timeline.overlay(time));
        if (s.closing < 0) scenes.wind.render(g, s, bar, time);
        if (!s.held) dark(g, s, time, w, h);
        if (free)
            for (TrackKey.Text x : s.timeline.texts(time)) // also on a black screen
{
                // the author sees all of it while the picture is still
                double least = s.paused && s.instance < 0 ? 1200 : 0;
                SceneText.draw(g, locale.text(x.text()), x.look(), Math.max(least, time - x.t()), Math.max(least, x.t() + x.ticks() - time), w, h);
            }
    }

    private static void dark(GuiGraphics g, ScenePlayback s, double time, int w, int h) {
        int overlay = s.timeline.overlay(time);
        if (s.paused && s.instance < 0) overlay = Ui.fade(overlay, 0.35f); // the author has to see what is in the dark
        if (overlay >>> 24 > 0) g.fill(0, 0, w, h, overlay);
    }

    private void subtitle(GuiGraphics g, ScenePlayback s, TrackKey.Subtitle sub, double time, int w, int h, int bar) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        // short fade at both ends of a subtitle
        double age = time - sub.t(), left = sub.t() + sub.ticks() - time;
        float alpha = (float) Math.max(0.05, Math.min(1, Math.min(age, left) / 4.0));
        int a = (int) (alpha * 255) << 24;
        Optional<ScenePayloads.Speaker> speaker =
                sub.speaker().map(ResourceLocation::toString).map(s.speakers::get);
        ResourceLocation face =
                speaker.flatMap(ScenePayloads.Speaker::skin).map(faces::texture).orElse(null);
        int beside = face != null ? FACE + PAD * 2 : 0;
        List<FormattedCharSequence> rows =
                font.split(Component.literal(locale.text(sub.text())), Math.min(MAX_WIDTH, w - 40) - beside);
        // as wide as the words, so the face is next to them
        int textWidth = speaker.map(p -> font.width(locale.text(p.nameKey()))).orElse(0);
        for (FormattedCharSequence row : rows) textWidth = Math.max(textWidth, font.width(row));
        int width = textWidth + beside;
        int nameRows = speaker.isPresent() ? 1 : 0;
        int tall = (rows.size() + nameRows) * (font.lineHeight + 1) - 3; // to the foot of the last letters
        int height = tall;
        if (face != null) height = Math.max(height, FACE);
        boolean own = bar < height + PAD * 2; // no black below to write on: a panel of its own
        int top = own ? h - 70 - height : h - bar + (bar - height) / 2;
        if (own) Game.slip(g, (w - width) / 2 - EDGE, top - EDGE, (w + width) / 2 + EDGE, top + height + EDGE, alpha);
        int x = (w - width) / 2;
        if (face != null) {
            Game.portrait(g, x, top + (height - FACE) / 2, FACE, alpha);
            Faces.draw(g, face, x, top + (height - FACE) / 2, FACE, alpha);
            x += FACE + PAD * 2;
        }
        float cx = x + textWidth / 2f, y = top + (height - tall) / 2f;
        if (speaker.isPresent()) {
            String name = locale.text(speaker.get().nameKey());
            if (own) Game.centered(g, font, name, cx, y, Ui.text(Game.gold(), alpha));
            else Ui.centered(g, font, name, cx, y, a | speaker.get().color() & 0xFFFFFF);
            y += font.lineHeight + 1;
        }
        for (FormattedCharSequence row : rows) {
            if (own) Game.centered(g, font, row, cx, y, Ui.text(Game.text(), alpha));
            else Ui.centered(g, font, row, cx, y, Ui.text(Game.bright(), alpha));
            y += font.lineHeight + 1;
        }
    }

    private void skipHint(GuiGraphics g, int w, int h, int bar) {
        Font font = Minecraft.getInstance().font;
        boolean armed = scenes.skip.armed();
        String key = Keys.label(scenes.skip.key);
        Component text = Component.translatable(armed ? "mce.scene.skip.confirm" : "mce.scene.skip", key);
        int color = armed ? Game.shine() : Ui.fade(Game.bright(), 0.5f);
        int y = bar > font.lineHeight + 4 ? (bar - Ui.INK) / 2 : 6;
        g.drawString(font, text, w - font.width(text) - 8, y, color);
    }
}
