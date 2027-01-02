package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Lamp;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** A large event as the player sees it (D277): a clock of blocks in the sky, then lanterns for its stages. */
final class HappeningView extends PlayView {
    /** So long a board with nothing to do on it stays. */
    private static final int STAYS = 140;
    /** The name is shown so long; the end stays so long. */
    private static final int NAMED = 110, ENDS = 110;
    /** The last seconds are counted aloud. */
    private static final int LAST = 10;

    private final PlayTools tools;
    private final HappeningBar bar = new HappeningBar();
    private final HappeningClock clock = new HappeningClock();

    private String name = "", title = "", world = "";
    private boolean on, inside, clocked;
    private JsonArray stages = new JsonArray();
    private int stage = -1, seconds, done, needs, over, since, ends;
    private float in, inWas;
    private Vec3 place = Vec3.ZERO;
    private double high, up;
    private BlockState block = Blocks.SHROOMLIGHT.defaultBlockState();

    HappeningView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        boolean first = !on || !name.equals(o.get("name").getAsString());
        name = o.get("name").getAsString();
        if (o.has("type")) whole(o); // not only news
        int was = stage, had = done;
        stage = o.get("stage").getAsInt();
        seconds = o.get("seconds").getAsInt();
        done = o.get("done").getAsInt();
        needs = o.get("needs").getAsInt();
        over = o.get("over").getAsInt();
        world = o.get("world").getAsString();
        place = vec(o.getAsJsonArray("place"));
        if (o.has("in")) inside = o.get("in").getAsBoolean();
        on = true;
        if (first) {
            bar.begin(stages.size());
            clock.clear();
            since = 0;
            ends = 0;
        } else if (stage != was) next(was);
        else if (done > had) {
            bar.beat();
            if (inside) MceSounds.play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f + 0.5f * done / Math.max(1, needs), 0.18f);
        }
        if (over != 0 && ends == 0) {
            ends = ENDS;
            since = 0;
            if (over > 0) bar.over(stages.size() - 1);
            if (inside) MceSounds.play(over > 0 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.BEACON_DEACTIVATE, over > 0 ? 1 : 0.6f, 0.7f);
        }
        if (stage < 0 && clocked && here()) clock.show(seconds);
        if (stage < 0 && !first && seconds > 0 && seconds <= LAST && near())
            MceSounds.play(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), seconds <= 3 ? 1.2f : 0.8f, 0.9f);
    }

    private void whole(JsonObject o) {
        title = o.has("title") ? tools.text().apply(o.get("title").getAsString()) : "";
        stages = o.has("stages") ? o.getAsJsonArray("stages") : new JsonArray();
        clocked = o.has("clock");
        if (!clocked) return;
        JsonObject c = o.getAsJsonObject("clock");
        high = c.has("high") ? c.get("high").getAsDouble() : 5;
        up = c.has("up") ? c.get("up").getAsDouble() : 6;
        block = WallMesh.state(c.has("block") ? c.get("block").getAsString() : "", Blocks.SHROOMLIGHT.defaultBlockState());
    }

    private void next(int was) {
        since = 0;
        if (was < 0) {
            clock.burst();
            if (near()) {
                MceSounds.play(SoundEvents.BEACON_ACTIVATE, 0.7f, 1);
                MceSounds.play(SoundEvents.BELL_BLOCK, 0.6f, 1);
            }
        } else if (stage > was) {
            bar.over(was);
            if (inside) MceSounds.play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.1f, 1);
        }
    }

    private boolean here() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension().location().toString().equals(world);
    }

    private boolean near() {
        LocalPlayer p = Minecraft.getInstance().player;
        return here() && p != null && p.position().distanceToSqr(place) < 160 * 160;
    }

    @Override
    void off(JsonObject o) {
        if (!o.get("name").getAsString().equals(name)) return;
        on = false;
        if (name.equals("mce_look")) clock.clear(); // the author has only looked at it
        else if (stage < 0) clock.burst();
    }

    @Override
    void reset() {
        on = false;
        in = inWas = 0;
        ends = 0;
        stage = -1;
        clock.clear();
    }

    private JsonObject now() {
        return stage >= 0 && stage < stages.size() ? stages.get(stage).getAsJsonObject() : null;
    }

    private boolean timed() {
        JsonObject s = now();
        return s != null && s.has("seconds") && s.get("seconds").getAsInt() > 0;
    }

    private String told() {
        JsonObject s = now();
        return s != null && s.has("text") ? tools.text().apply(s.get("text").getAsString()) : "";
    }

    /** How far the stage is. */
    private float part() {
        if (over > 0) return 1;
        if (needs > 0) return done / (float) needs;
        JsonObject s = now();
        return timed() ? 1 - seconds / (float) s.get("seconds").getAsInt() : 0;
    }

    /** The clock in the sky says it already, and nothing hangs on the screen without need. */
    private boolean shows() {
        if (ends > 0) return inside || in > 0;
        if (!on) return false;
        if (stage < 0) return since < STAYS || seconds <= LAST && !near() || inside && !clocked || seconds % 60 == 0 && seconds <= 600;
        return inside && (needs > 0 || timed() || since < STAYS && !(told().isEmpty() && title.isEmpty()));
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        inWas = in;
        since++;
        if (ends > 0) ends--;
        in = Mth.clamp(in + (shows() ? 0.07f : -0.05f), 0, 1);
        if (in > 0) bar.tick(over > 0 ? stages.size() : stage, part(), stage < 0 || since < NAMED || over != 0);
        if (!clock.gone()) clock.tick(middle(), p.getEyePosition());
    }

    private Vec3 middle() {
        return place.add(0, up, 0);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || clock.gone() || !here()) return;
        Vec3 eye = e.getCamera().getPosition(), at = middle().subtract(eye);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        clock.draw(e.getPoseStack(), at, high, block, partial);
        if (stage < 0 && block.getLightEmission() > 0)
            tools.lights()
                    .add(
                            "happening " + name,
                            at.add(0, high / 2, 0).toVector3f(),
                            new Vec3(0, -1, 0).toVector3f(),
                            new Lamp(0xFFC480, 1.6f, (float) Math.min(40, 8 + high * 2), Optional.empty(), 0.35, 0.05, false, 0));
    }

    int low() {
        return in > 0.03f ? bar.low : 0;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float alpha = Ui.settle(Mth.lerp(partial, inWas, in));
        if (alpha < 0.03f) return;
        boolean goal = needs > 0 && over == 0;
        String text = over > 0 ? I18n.get("mce.happening.over")
                : over < 0 ? I18n.get("mce.happening.lost")
                : stage < 0 ? I18n.get("mce.happening.in", HappeningClock.words(seconds))
                : told();
        String time = over == 0 && timed() ? HappeningClock.words(seconds) : "";
        int news = tools.taken().getAsInt();
        bar.draw(g, Minecraft.getInstance().font, new HappeningBar.Words(title, text, goal ? done + " / " + needs : "", time), stage, goal, alpha, news == 0 ? 0 : news + 13, partial);
    }
}
