package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Action;
import dev.mce.data.model.Journey;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** It gets dark, steps are heard, words light up; then it is another place or another hour (D169). */
final class SkipView extends PlayView {
    /** Ticks between two steps in the dark, and how long the client waits for the land at most. */
    private static final int STEP = 9, LOADS = 160;

    private static final int LEAST = 6;

    private final PlayTools tools;
    private Journey.Skip what;
    private int now = -1;
    private double veil, dark;
    private long last;
    private int age, since;
    private LightTitle title;
    private SoundType floor;
    private float yaw, pitch;
    private boolean told;

    SkipView(PlayTools tools) {
        this.tools = tools;
    }

    void listen(IEventBus bus) {
        bus.addListener(ScreenEvent.Render.Post.class, e -> {
            if (e.getScreen() != null) picture(e.getGuiGraphics());
        });
    }

    boolean on() {
        return veil > 0 || now >= 0;
    }

    @Override
    void on(JsonObject o) {
        int was = now;
        now = o.remove("now").getAsInt();
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> what = (Journey.Skip) a);
        if (what == null) {
            now = -1;
            return;
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (was < 0) begins(p);
        if (now > 0) veil = 1;
        if (now == 1) { // the server has put the player there by now
            yaw = p.getYRot();
            pitch = p.getXRot();
        }
        since = 0;
        told = false;
    }

    private void begins(LocalPlayer p) {
        age = 0;
        dark = 0;
        last = Util.getMillis();
        floor = p.getBlockStateOn().getSoundType(p.level(), p.getOnPos(), p);
        String words = what.text().map(tools.text()).orElse("");
        String small = what.sub().map(tools.text()).orElse("");
        if (!words.isEmpty() || !small.isEmpty()) {
            JsonObject light = new JsonObject();
            light.addProperty("as", "light");
            title = new LightTitle(light, TitleView.lines(words.isEmpty() ? small : words, LightTitle.WHOLE), words.isEmpty() ? "" : small);
        }
        MceSounds.play("night_out", 0.8f, 0.4f);
    }

    /** The world is there again. */
    @Override
    void off(JsonObject o) {
        now = -1;
    }

    @Override
    void reset() {
        now = -1;
        veil = 0;
        what = null;
        if (title != null) title.gone();
        title = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (what == null) return;
        age++;
        since++;
        if (now == 1 && what.elsewhere()) steps(p);
        if (now != 2 || told || since < LEAST || !there(p) && since < LOADS) return;
        told = true;
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.yHeadRot = p.yHeadRotO = p.yBodyRot = p.yBodyRotO = yaw;
        JsonObject o = new JsonObject();
        o.addProperty("light", true);
        send("skip", o);
        MceSounds.play("night_in", 0.8f, 0.4f);
    }

    /** The land around the player has come and is drawn. */
    private static boolean there(LocalPlayer p) {
        return p.level().hasChunkAt(p.blockPosition())
                && Minecraft.getInstance().levelRenderer.hasRenderedAllSections();
    }

    /** Those who go are heard: first the old floor and nearer, then the new one. */
    private void steps(LocalPlayer p) {
        if (what.look() != Journey.Look.DARK || since % STEP != 4) return;
        double way = since / (what.lasts() * 20);
        if (way > 0.9) return;
        SoundType s = way < 0.5 ? floor : p.getBlockStateOn().getSoundType(p.level(), p.getOnPos(), p);
        float loud = (float) (0.1 + 0.34 * Math.abs(way - 0.5) * 2);
        for (int k = 0; k <= Math.min(2, what.with().size()); k++)
            p.level()
                    .playLocalSound(
                            p.getX() + k * 1.5 - 1,
                            p.getY(),
                            p.getZ() + 1 - k,
                            s.getStepSound(),
                            SoundSource.PLAYERS,
                            loud * (k == 0 ? 1 : 0.6f),
                            s.getPitch() * (0.9f + 0.05f * k + 0.06f * (since / STEP % 2)),
                            false);
    }

    // --- the picture ---

    private void step() {
        long time = Util.getMillis();
        double by = Math.min(0.1, (time - last) / 1000.0);
        last = time;
        if (what == null) return;
        double fade = Math.max(0.05, what.fade());
        boolean opens = now < 0 || now == 2 && told;
        veil = Mth.clamp(veil + (opens ? -by : by) / fade, 0, 1);
        if (veil >= 1) dark += by;
        if (veil <= 0 && now < 0) reset();
    }

    /** Before everything else on the screen. */
    void draw(GuiGraphics g) {
        step();
        if (Minecraft.getInstance().screen == null) picture(g);
    }

    private void picture(GuiGraphics g) {
        if (veil < 0.004 || what == null) return;
        float shown = (float) Mth.smoothstep(veil);
        g.pose().pushPose();
        g.pose().translate(0, 0, 900); // over windows and what they show at the mouse
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF000000 | Tint.NIGHT_MENU_DARK.now(), shown));
        if (title != null) {
            double all = what.lasts(), way = Mth.clamp(dark / (all * 0.62), 0, 1);
            float words = (float) Mth.clamp((dark - all * 0.3) / 0.6, 0, 1);
            title.draw(g, (float) Mth.smoothstep(way), (float) Mth.clamp(dark / 0.5, 0, 1), shown, words);
        }
        g.pose().popPose();
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (now < 1) return;
        var i = e.getInput();
        i.forwardImpulse = i.leftImpulse = 0;
        i.up = i.down = i.left = i.right = i.jumping = i.shiftKeyDown = false;
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (now < 0) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }
}
