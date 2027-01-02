package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** A defence as the player sees it (D270): the fence above, a red glow where a wave will come from, skulls at the edges. */
final class DefendView extends PlayView {
    /** More of them at once say nothing. */
    private static final int SKULLS = 5;
    /** Nearer than that they are seen or heard. */
    private static final double NEAR = 5;

    private final PlayTools tools;
    private final DefendBar bar = new DefendBar();

    private String name = "", title = "", words = "";
    private boolean on, fights, guards;
    private int wave, waves, left;
    private float part = 1, in, inWas, glow;
    private Vec3 place = Vec3.ZERO;
    private List<Vec3> spots = List.of();
    private final List<Integer> foes = new ArrayList<>();

    DefendView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        boolean first = !on || !name.equals(o.get("name").getAsString());
        name = o.get("name").getAsString();
        if (o.has("waves")) { // the whole of it, not only news
            waves = o.getAsJsonArray("waves").size();
            title = o.has("title") ? tools.text().apply(o.get("title").getAsString()) : "";
        }
        float now = o.get("part").getAsFloat();
        if (first) bar.begin(now);
        else if (now < part) bar.hit(part, now);
        on = true;
        part = now;
        wave = o.get("wave").getAsInt();
        fights = o.get("fights").getAsBoolean();
        guards = o.get("guards").getAsBoolean();
        left = o.get("left").getAsInt();
        place = vec(o.getAsJsonArray("place"));
        spots = points(o, "spots");
        foes.clear();
        o.getAsJsonArray("foes").forEach(x -> foes.add(x.getAsInt()));
        int over = o.has("over") ? o.get("over").getAsInt() : 0;
        words = over > 0 ? I18n.get("mce.defend.held")
                : over < 0 ? I18n.get("mce.defend.fell")
                : fights ? I18n.get("mce.defend.wave", wave + 1, waves)
                : I18n.get(wave == 0 ? "mce.defend.first" : "mce.defend.next", left);
        if (over != 0) foes.clear();
    }

    @Override
    void off(JsonObject o) {
        if (o.get("name").getAsString().equals(name)) on = false;
    }

    @Override
    void reset() {
        on = false;
        in = inWas = glow = 0;
        foes.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        inWas = in;
        in = Mth.clamp(in + (on ? 0.07f : -0.025f), 0, 1);
        if (in == 0) return;
        bar.tick(part);
        glow += ((on && !fights ? 1 : 0) - glow) * 0.06f;
        if (glow < 0.1f || p.tickCount % 2 != 0) return;
        var random = p.getRandom();
        for (Vec3 s : spots) { // the ground there is uneasy
            if (s.distanceToSqr(p.position()) > 64 * 64) continue;
            double a = random.nextDouble() * Mth.TWO_PI, r = random.nextDouble() * 1.8;
            p.level().addParticle(ParticleTypes.LARGE_SMOKE, s.x + Math.cos(a) * r, s.y + 0.1, s.z + Math.sin(a) * r, 0, 0.05, 0);
            if (random.nextInt(3) == 0) p.level().addParticle(ParticleTypes.LAVA, s.x + Math.cos(a) * r, s.y + 0.1, s.z + Math.sin(a) * r, 0, 0, 0);
        }
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || glow < 0.03f) return;
        Vec3 eye = e.getCamera().getPosition();
        float time = bar.age() + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float beat = 0.75f + 0.25f * Mth.sin(time * 0.16f);
        for (int i = 0; i < spots.size(); i++) {
            Vec3 at = spots.get(i).add(0, 0.9, 0);
            if (at.distanceToSqr(eye) > 64 * 64) continue;
            tools.lights()
                    .add(
                            "defend" + i,
                            at.subtract(eye).toVector3f(),
                            new Vec3(0, 1, 0).toVector3f(),
                            new Lamp(0xFF5A30, 2.6f * glow * beat, 9, Optional.empty(), 0.35, 0.1, false, 0));
        }
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float alpha = Ui.settle(Mth.lerp(partial, inWas, in));
        if (alpha < 0.03f) return;
        if (on && fights) edges(g, partial);
        int news = tools.taken().getAsInt(); // it stands under that
        bar.draw(g, Minecraft.getInstance().font, title, words, fights ? foes.size() : 0, guards, part, alpha, news == 0 ? 0 : news + 16, partial);
    }

    /** Where those are who are not seen: a skull at the edge, larger the nearer they are. */
    private void edges(GuiGraphics g, float partial) {
        LocalPlayer p = Minecraft.getInstance().player;
        List<Entity> all = new ArrayList<>();
        for (int id : foes) {
            Entity e = id < 0 ? null : p.level().getEntity(id);
            if (e != null && e.isAlive() && e.distanceTo(p) > NEAR) all.add(e);
        }
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
        int shown = 0;
        for (Entity e : all) {
            Projection.Spot s = tools.screen().of(g, e.getPosition(partial).add(0, e.getBbHeight() * 0.6, 0));
            float out = Projection.outside(g, s);
            if (out < 0.05f) continue;
            bar.skull(g, s, out * Mth.clamp(1.25f - e.distanceTo(p) / 60, 0.35f, 1));
            if (++shown == SKULLS) return;
        }
    }
}
