package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Covers;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

/**
 * A comic is read page by page (D108): the moth flies round a picture and draws its lines, colours follow, then the
 * words come one after another. The player goes on when they have read.
 */
final class ComicScreen extends Screen implements Covers {
    private static final float LINES = 16, COLOURS = 12, WORDS = 12, TURN = 10;

    /** @param panel it begins with; @param word -1 is the picture itself */
    private record Step(ComicPage.Cell panel, int word, float begins, float stays) {}

    private final PlayTools tools;
    private final Runnable done;
    private final String style;
    private final List<ComicPage> pages;
    private final List<Step> steps = new ArrayList<>();
    private int page, heard;
    /** Of this page, in ticks. */
    private float time;
    /** 0 while it is read, then up to 1 as it goes. */
    private float gone;

    private boolean goes, over;
    private long last;
    private double mothX = -1, mothY;
    private boolean right = true;
    private float shake;

    ComicScreen(PlayTools tools, JsonObject o, Runnable done) {
        super(Component.translatable("mce.play.comic"));
        this.tools = tools;
        this.done = done;
        style = ComicPage.style(o);
        pages = ComicPage.of(o.has("panels") ? o.getAsJsonArray("panels") : new JsonArray());
        open(0);
        MceSounds.play("night_in", 1.2f, 0.35f);
    }

    private void open(int i) {
        page = i;
        time = gone = 0;
        heard = 0;
        goes = false;
        steps.clear();
        if (i >= pages.size()) return;
        float t = 4;
        for (ComicPage.Cell c : pages.get(i).cells) {
            c.drawn = c.filled = 0;
            JsonArray words = words(c);
            steps.add(new Step(c, -1, t, LINES + COLOURS + (words.isEmpty() ? 14 : 0)));
            t += LINES + COLOURS + (words.isEmpty() ? 14 : 0);
            for (int k = 0; k < words.size(); k++) {
                float stays = WORDS + 10 + said(words.get(k).getAsJsonObject()).length() * 0.9f;
                steps.add(new Step(c, k, t, stays));
                t += stays;
            }
        }
    }

    private static JsonArray words(ComicPage.Cell c) {
        return c.o.get("words") instanceof JsonArray a ? a : new JsonArray();
    }

    private String said(JsonObject w) {
        return tools.text().apply(w.get("text").getAsString());
    }

    @Override
    protected void init() {
        int h = height - 46, w = Math.min(width - 36, h * 16 / 9);
        for (ComicPage p : pages) p.layout((width - w) / 2, 16, (width + w) / 2, 16 + h);
    }

    /** Everything on the page is there. */
    private boolean read() {
        return steps.isEmpty() || time >= steps.get(steps.size() - 1).begins + WORDS;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0.02f : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        time += dt * 20;
        shake = Math.max(0, shake - dt * 2.2f);
        if (goes) gone += dt * 20 / TURN;
        boolean end = page >= pages.size() - 1;
        if (page >= pages.size() || gone >= 1 && end) {
            onClose();
            return;
        }
        if (gone >= 1) open(page + 1);
        end = page >= pages.size() - 1;
        float in = page == 0 ? Mth.clamp(time / 6, 0, 1) : 1, seen = end ? 1 - gone : 1;
        g.fill(0, 0, width, height, Ui.fade(Tint.REEL_DARK.now(), in * seen));
        ComicPage p = pages.get(page);
        sounds();
        for (Step s : steps) {
            if (s.word >= 0) continue;
            s.panel.drawn = Mth.clamp((time - s.begins) / LINES, 0, 1);
            s.panel.filled = Mth.clamp((time - s.begins - LINES * 0.75f) / COLOURS, 0, 1);
        }
        g.pose().pushPose();
        double slide = page == 0 ? 0 : 1 - ReelScreen.ease(time / TURN);
        double off = (slide - (end ? 0 : ReelScreen.ease(gone))) * (width + 40);
        g.pose()
                .translate(
                        Math.round(off + Math.sin(now * 0.09) * shake * 5),
                        Math.round(Math.cos(now * 0.11) * shake * 4),
                        0);
        p.sheet(g, style, 9, in * seen);
        p.draw(g, style, in * seen);
        for (Step s : steps) {
            if (s.word < 0) continue;
            JsonObject w = words(s.panel).get(s.word).getAsJsonObject();
            var spot = ComicWords.spot(p, s.panel, w, said(w), s.word);
            ComicWords.draw(g, w, spot, style, Mth.clamp((time - s.begins) / WORDS, 0, 1), in * seen);
        }
        moth(g, dt, in * seen);
        g.pose().popPose();
        bottom(g, in * seen);
    }

    private void sounds() {
        while (heard < steps.size() && time >= steps.get(heard).begins) {
            Step s = steps.get(heard++);
            if (s.word >= 0) {
                JsonObject w = words(s.panel).get(s.word).getAsJsonObject();
                boolean boom = ComicWords.kind(w).equals("boom");
                if (boom) shake = Math.max(shake, 0.5f);
                MceSounds.play(SoundEvents.UI_LOOM_SELECT_PATTERN, boom ? 0.6f : 1.5f, 0.35f);
                continue;
            }
            MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 1.4f, 0.4f);
            if (s.panel.o.has("shake")) shake = s.panel.o.get("shake").getAsFloat();
            if (!s.panel.o.has("sound")) continue;
            ResourceLocation id = ResourceLocation.parse(s.panel.o.get("sound").getAsString());
            var known = BuiltInRegistries.SOUND_EVENT.getOptional(id);
            MceSounds.play(known.orElseGet(() -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id)), 1, 1);
        }
    }

    /** Round the picture it draws, then to the words, then it waits below. */
    private void moth(GuiGraphics g, float dt, float alpha) {
        Step now = null;
        for (Step s : steps) if (time >= s.begins) now = s;
        if (now == null) now = steps.get(0);
        ComicPage p = pages.get(page);
        Vec2 to;
        double fast = 5;
        if (read()) to = new Vec2(p.right + 6, p.bottom - 26);
        else if (now.word < 0) {
            to = round(now.panel, Mth.clamp((time - now.begins) / LINES, 0, 1));
            fast = 16;
        } else {
            JsonObject w = words(now.panel).get(now.word).getAsJsonObject();
            var spot = ComicWords.spot(p, now.panel, w, said(w), now.word);
            to = new Vec2(spot.x1() + 10, spot.y0() - 6);
        }
        if (mothX < 0) {
            mothX = to.x - 60;
            mothY = to.y - 20;
        }
        double k = 1 - Math.exp(-dt * fast), dx = (to.x - mothX) * k;
        if (Math.abs(dx) > 0.4) right = dx > 0;
        mothX += dx;
        mothY += (to.y + Math.sin(HeroFigure.ticks() / 7) * 2 - mothY) * k;
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        MothPicture.draw(g, mothX, mothY, right, alpha, style.equals("night") ? 46 : 0);
        g.pose().popPose();
    }

    private static Vec2 round(ComicPage.Cell c, float part) {
        int w = c.x1 - c.x0, h = c.y1 - c.y0, low = c.low1 - c.low0;
        float go = (w + h + low + h) * part;
        if (go < w) return new Vec2(c.x0 + go, c.y0);
        go -= w;
        if (go < h) return new Vec2(Mth.lerp(go / h, c.x1, c.low1), c.y0 + go);
        go -= h;
        if (go < low) return new Vec2(c.low1 - go, c.y1);
        go -= low;
        return new Vec2(Mth.lerp(go / h, c.low0, c.x0), c.y1 - go);
    }

    private void bottom(GuiGraphics g, float alpha) {
        String s = pages.size() > 1 ? (page + 1) + " / " + pages.size() : "";
        String key = I18n.get(read() ? "mce.play.comic.next" : "mce.play.comic.all");
        g.drawString(font, s, 10, height - 11, Ui.text(Game.muted(), alpha), false);
        if (alpha > 0.03f)
            g.drawString(font, key, width - 10 - font.width(key), height - 11, Ui.text(Game.muted(), alpha), false);
    }

    // --- reading ---

    /** First everything on the page is shown, then it is turned. */
    private void next() {
        if (goes) return;
        if (read()) {
            goes = true;
            if (page < pages.size() - 1) MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.8f);
            return;
        }
        Step to = null;
        for (Step s : steps) if (to == null && s.begins > time) to = s;
        time = to == null ? steps.get(steps.size() - 1).begins + WORDS : to.begins;
    }

    @Override
    public boolean covers() {
        return (page > 0 || time > 7) && !(goes && page >= pages.size() - 1);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) onClose();
        else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_RIGHT) next();
        else if (key == GLFW.GLFW_KEY_LEFT && page > 0 && !goes) open(page - 1);
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        next();
        return true;
    }

    @Override
    public void removed() {
        if (!over) done.run();
        over = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
