package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.MceSounds;
import dev.mce.client.SkinEvent;
import dev.mce.client.ui.Game;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What was before (D107): the moth flies along a wall with pictures of what the player has seen themselves, and into the last
 * one, which is where the player is now.
 */
final class MemoryScreen extends ReelScreen {
    private static final int W = 64, H = 36, PITCH = 112, LOW = 34, TALL = 104, VIEW = 112;
    private static final int GO = 34, FIRST = 58, INTO = 34, BACK = 16;

    private final List<WallStage.Picture> pictures = new ArrayList<>();
    private final List<String> words = new ArrayList<>(), wanted = new ArrayList<>();
    private final List<DynamicTexture> own = new ArrayList<>();

    MemoryScreen(PlayTools tools, JsonObject o, Runnable done) {
        super(Component.translatable("mce.play.previously"), done);
        JsonArray all = o.getAsJsonArray("moments");
        JsonObject how = o.has("look") ? o.getAsJsonObject("look") : null;
        String title =
                o.has("title") ? tools.text().apply(o.get("title").getAsString()) : I18n.get("mce.play.previously");
        Relief r = new Relief(PITCH * (all.size() + 1) + 60, TALL);
        r.ledge(LOW + H + 15, 1);
        r.ledge(LOW - 20, 2);
        boolean[][] name = Relief.word(title);
        double middle = 30 + PITCH / 2.0;
        int high = LOW + H / 2 + 5;
        write(r, name, (int) (middle - name[0].length / 2.0), high, WallLook.carved(how), 12);
        stops.add(new Stop(middle, 0, 0, FIRST));
        for (int i = 0; i < all.size(); i++) {
            JsonObject m = all.get(i).getAsJsonObject();
            double x = middle + PITCH * (i + 1);
            r.frame((int) x - W / 2, LOW, W, H);
            r.pillar((int) (x - PITCH / 2.0) - 2, 5, LOW - 20, LOW + H + 15);
            String text = tools.text().apply(m.get("text").getAsString());
            var p = new WallStage.Picture((int) x - W / 2, LOW, W, H);
            pictures.add(p);
            words.add(text);
            wanted.add(m.has("picture") ? m.get("picture").getAsString() : "");
            if (m.has("data")) p.texture = read(m.get("data").getAsString());
            stops.add(new Stop(x, end(), GO, 56 + Math.min(120, text.length())));
        }
        WallLook l = WallLook.of(how);
        stage = new WallStage(tools, r, l.wall(), l.letters(), l.frame(), new Vec3(middle - 60, high + 8, 14));
        stage.pictures = pictures;
        stage.moth.size = 0.8f;
        stage.dust.grain = 0.5f;
        stage.air = 1.4f;
        MceSounds.play("night_in", 1.1f, 0.5f);
    }

    private ResourceLocation read(String data) {
        try {
            var t = new DynamicTexture(NativeImage.read(
                    new java.io.ByteArrayInputStream(Base64.getDecoder().decode(data))));
            own.add(t);
            return Minecraft.getInstance().getTextureManager().register("mce_memory", t);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    void sets(int i) {
        if (i > 0) MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.75f + 0.08f * i, 0.6f);
    }

    @Override
    void paint(GuiGraphics g, float dt, int i) {
        float into = (float) ease((time - end()) / INTO), back = Mth.clamp((time - end() - INTO) / BACK, 0, 1);
        WallStage.Picture lastOne = pictures.get(pictures.size() - 1);
        if (time > end() + INTO) { // the picture is where the player is
            if (lastOne.texture != null) {
                g.setColor(1, 1, 1, 1 - back);
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                g.blit(lastOne.texture, 0, 0, width, height, 0, 0, 1, 1, 1, 1);
                g.setColor(1, 1, 1, 1);
            } else veil(g, 1 - back);
            if (back >= 1) onClose();
            return;
        }
        List<WallStage.Lamp> lamps = new ArrayList<>();
        for (int k = 0; k < pictures.size(); k++) {
            var p = pictures.get(k);
            if (p.texture == null && !wanted.get(k).isEmpty())
                p.texture =
                        NeoForge.EVENT_BUS.post(new SkinEvent(wanted.get(k))).texture();
            Stop s = stops.get(k + 1);
            float in = (float) ease((time - s.begins() - GO * 0.6) / 14), out = (float) ease((time - s.ends()) / 24);
            p.shown = in * (1 - 0.82f * (k == pictures.size() - 1 ? 0 : out));
            // a small light under each picture
            lamps.add(new WallStage.Lamp(new Vec3(s.x(), LOW - 9, 7), 1.7f * p.shown));
        }
        stage.lamps = lamps;
        fly(dt, i, into);
        double away = WallStage.away(VIEW, width, height);
        Stop s = stops.get(i);
        double slow = Mth.clamp((time - s.begins()) / (s.goes() + s.stays()), 0, 1), fx = focus();
        double y = LOW + H / 2.0 - 3;
        Vec3 from = new Vec3(fx - 5 + 8 * slow, y - 3, away * (1.04 - 0.07 * slow)), look = new Vec3(fx, y, 0);
        Vec3 full = new Vec3(lastOne.x + W / 2.0, LOW + H / 2.0, WallStage.away(W, width, height) * 0.985 + 0.45);
        stage.aim(from.lerp(full, into), look.lerp(new Vec3(full.x, full.y, 0), into), width, height);
        stage.draw(g, time);
        if (i == 0) return;
        int low = (int) stage.seen(new Vec3(s.x(), LOW - 7, 1)).y;
        words(g, words.get(i - 1), width / 2, low, Math.min(400, width - 60), true, Game.bright(), reads(s));
    }

    private void fly(float dt, int i, float into) {
        double t = time, fx = focus(), moving = moving(i);
        boolean first = i == 0;
        Vec3 goal = first
                ? new Vec3(fx - 34 + 74 * ease(t / FIRST), LOW + H / 2.0 + 13, 9)
                : new Vec3(fx + W / 2.0 + 9, LOW + H - 7, 8);
        goal = goal.add(Math.sin(t * 0.09) * 1.5, Math.sin(t * 0.19) * 1.4 - moving * 4, moving * 6);
        stage.moth.power = Math.max(0.05f, 1 - into * 1.6f);
        Vec3 at = stage.moth.at().scale(1 / WallStage.BLOCK).lerp(goal, 1 - Math.exp(-dt * 6));
        stage.moth.step(dt, WallStage.real(at), Vec3.ZERO, first || moving > 0.1 ? -78 : -100, 18);
    }

    @Override
    public void removed() {
        super.removed();
        own.forEach(DynamicTexture::close);
        own.clear();
    }
}
