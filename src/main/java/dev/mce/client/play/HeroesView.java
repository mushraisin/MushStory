package dev.mce.client.play;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.LookOverEvent;
import dev.mce.client.MceSounds;
import dev.mce.client.SoundLevelEvent;
import dev.mce.client.look.Tint;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Going over from one character to another (D91): the world grows dark, a moth flies in {@link Night} from one to the
 * other, and where it sits down the player opens their eyes.
 */
final class HeroesView extends PlayView {
    private enum Stage {
        NONE,
        /** The world grows dark. */
        OUT,
        /** The player chooses, or watches where the moth flies. */
        NIGHT,
        /** The chosen one is seen near, then nothing. */
        NEAR,
        /** Until the other place is there. */
        DARK,
        /** The other one is seen from behind, then through their eyes. */
        IN
    }

    private static final double OUT = 1.0, NEAR = 1.6, LATE = 12;

    private final PlayTools tools;
    private final KeyMapping key;
    private final KeyHints hints;
    private final NightSky sky = new NightSky();
    private final NightWords words = new NightWords();
    private final List<HeroCard> all = new ArrayList<>();
    private final List<Integer> may = new ArrayList<>();
    private int now, next = -1;
    private boolean must, fly, moved, sent, back;
    /** An author only looks at the choice: nothing comes of it. */
    private boolean look;
    private double near = NEAR;
    private Stage stage = Stage.NONE;
    private double time, veil, until;
    private long last;
    private Night night;
    private NightScreen screen;
    private Waking waking;

    HeroesView(PlayTools tools, KeyMapping key, KeyHints hints) {
        this.tools = tools;
        this.key = key;
        this.hints = hints;
    }

    /** The picture belongs to this. */
    boolean busy() {
        return stage != Stage.NONE;
    }

    // --- what the server says ---

    @Override
    void on(JsonObject o) {
        boolean shows = o.has("look");
        if (look && !shows) return; // told once more when the look is over
        if (shows) reset();
        look = shows;
        now = o.get("now").getAsInt();
        next = o.get("next").getAsInt();
        fly = o.get("fly").getAsBoolean();
        must = o.get("must").getAsBoolean();
        int left = o.get("left").getAsInt();
        until = left > 0 ? Util.getMillis() / 1000.0 + left / 20.0 : 0;
        all.clear();
        for (JsonElement e : o.getAsJsonArray("all"))
            all.add(HeroCard.of(e.getAsJsonObject(), all.size(), tools.text()));
        boolean could = !may.isEmpty();
        may.clear();
        o.getAsJsonArray("may").forEach(i -> may.add(i.getAsInt()));
        hints.keep(!may.isEmpty() && !must, !could, key, "mce.play.heroes");
        if (may.isEmpty() && screen != null && stage != Stage.NEAR) screen.done(); // the time is up
        if (look) {
            go(Stage.OUT);
            return;
        }
        switch (o.get("stage").getAsInt()) {
            case 1 -> {
                if (stage == Stage.NONE) go(Stage.OUT);
            }
            case 2 -> moved = true;
            default -> {
                if (moved) finish();
            }
        }
    }

    // --- from one to the next ---

    private void go(Stage to) {
        stage = to;
        time = 0;
        switch (to) {
            case OUT -> {
                back = sent = moved = false;
                wake(true);
                MceSounds.play("night_in", 1, 0.8f);
            }
            case NIGHT -> {
                sleep();
                List<Night.Place> places = new ArrayList<>();
                int first = 0;
                for (HeroCard o : all) {
                    boolean shown = next >= 0 ? o.index() == now || o.index() == next : may.contains(o.index());
                    if (!shown || o.isle() == null) continue;
                    if (o.index() == now) first = places.size();
                    places.add(new Night.Place(o.index(), new HeroFigure(tools, o), new IsleLook(o.isle())));
                }
                if (places.isEmpty()) {
                    go(next >= 0 ? Stage.DARK : Stage.NONE);
                    return;
                }
                night = new Night(tools, sky, places, first);
                if (next < 0)
                    Minecraft.getInstance().setScreen(screen = new NightScreen(new Choice(), must, this::left));
            }
            case NEAR -> {
                near = Math.max(NEAR, night.push());
                MceSounds.play("night_take", 1, 0.8f);
            }
            case IN -> {
                shut();
                wake(false);
                MceSounds.play("night_out", 1, 0.8f);
            }
            default -> {}
        }
    }

    /** Once in every picture, as the world and its ticks may stand almost still. */
    private void step(LocalPlayer p) {
        long at = Util.getMillis();
        float dt = Math.min(0.1f, (at - last) / 1000f);
        last = at;
        time += dt;
        if (night != null) night.step(dt);
        if (waking != null) waking.step(p, dt);
        boolean dark = stage == Stage.OUT && time > 0.35
                || stage == Stage.DARK
                || stage == Stage.NEAR && time > near - 0.45
                || back;
        double fast = stage == Stage.OUT ? 1.6 : stage == Stage.NEAR ? 2.6 : back ? 2.5 : 1.3;
        veil = Mth.clamp(veil + (dark ? dt : -dt) * fast, 0, 1);
        switch (stage) {
            case OUT -> {
                if (time > OUT + 0.1) go(fly || next < 0 ? Stage.NIGHT : Stage.DARK);
            }
            case NIGHT -> night(p);
            case NEAR -> {
                if (time > near) go(Stage.DARK);
            }
            case DARK -> {
                shut();
                if (look) {
                    over();
                    return;
                }
                if (!sent) told("dark", true);
                sent = true;
                if (moved && (ready(p) || time > LATE) && time > 0.35) go(Stage.IN);
            }
            case IN -> {
                if (time > Waking.IN) {
                    told("landed", true);
                    finish();
                }
            }
            default -> {}
        }
    }

    private void wake(boolean leaves) {
        sleep();
        waking = new Waking(tools, sky, Minecraft.getInstance().player, leaves);
    }

    private void sleep() {
        if (waking != null) waking.close();
        waking = null;
    }

    private void night(LocalPlayer p) {
        if (back) {
            if (veil >= 1) {
                shut();
                stage = Stage.NONE;
                back = false;
                if (look) over();
            }
            return;
        }
        if (next < 0) return;
        // the story has chosen: the moth looks around, then flies there
        int to = 0;
        while (to < night.all.size() - 1 && night.all.get(to).index != next) to++;
        if (night.place() != to) {
            if (time > 1.3) {
                night.to(to);
                MceSounds.play("night_move", 1, 0.7f);
                time = 0;
            }
        } else if (night.settled() && time > 1.7) go(Stage.NEAR);
    }

    private static boolean ready(LocalPlayer p) {
        BlockPos at = p.blockPosition();
        return p.level().hasChunkAt(at) && Minecraft.getInstance().levelRenderer.isSectionCompiled(at);
    }

    private static void told(String what, boolean is) {
        JsonObject o = new JsonObject();
        o.addProperty(what, is);
        send("heroes", o);
    }

    private void shut() {
        if (night != null) night.close();
        night = null;
        if (screen != null) screen.done();
        screen = null;
    }

    private void finish() {
        shut();
        sleep();
        stage = Stage.NONE;
        moved = false;
    }

    /** Back to the editor. */
    private void over() {
        reset();
        NeoForge.EVENT_BUS.post(new LookOverEvent());
    }

    // --- the player chooses ---

    private final class Choice implements NightScreen.Hands {
        private boolean may() {
            return stage == Stage.NIGHT && next < 0 && !back && time > 0.3;
        }

        @Override
        public void step(int by) {
            int to = Math.floorMod(
                    night == null ? 0 : night.place() + by, Math.max(1, night == null ? 1 : night.all.size()));
            if (!may() || to == night.place()) return;
            night.to(to);
            MceSounds.play("night_move", 0.94f + to * 0.05f, 0.7f);
        }

        @Override
        public void click(double x, double y) {
            if (!may()) return;
            int over = words.over(tools.screen(), night, x, y);
            if (over == night.place()) take();
            else if (over >= 0) step(over - night.place());
        }

        @Override
        public void take() {
            if (!may()) return;
            JsonObject o = new JsonObject();
            o.addProperty("pick", night.chosen());
            boolean other = night.chosen() != now;
            screen.done();
            if (!look) send("heroes", o);
            if (other || look) go(Stage.NEAR);
            else back = true;
        }
    }

    /** The screen is gone; without a choice the player goes back to where they were. */
    private void left(boolean away) {
        screen = null;
        if (!look) told("open", false);
        if (away && stage == Stage.NIGHT) back = true;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        boolean asked = false;
        while (key.consumeClick()) asked = true;
        if (asked && free && stage == Stage.NONE && may.isEmpty() && all.size() > 1)
            p.displayClientMessage(Component.translatable("mce.play.heroes.wait"), true);
        if (stage != Stage.NONE || may.isEmpty() || !free || veil > 0 || !(asked || must)) return;
        told("open", true);
        go(Stage.OUT);
    }

    // --- the picture ---

    @Override
    void placed(CameraPlacedEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (stage == Stage.NONE && veil <= 0) last = Util.getMillis();
        if (stage == Stage.NONE && veil <= 0) return;
        step(p);
        if (night != null) night.camera(e);
        else if (waking != null) waking.camera(e, p);
    }

    @Override
    boolean instead() {
        return night != null;
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (night != null) night.render(e);
        else if (waking != null) waking.render(e);
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        if (night != null) e.setFOV(40);
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        if (night != null) NightSky.clear(e);
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (stage == Stage.NONE) return;
        var i = e.getInput();
        i.forwardImpulse = i.leftImpulse = 0;
        i.up = i.down = i.left = i.right = i.jumping = i.shiftKeyDown = false;
    }

    @Override
    void use(InputEvent.InteractionKeyMappingTriggered e) {
        if (stage == Stage.NONE) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    /** The world is hardly heard from here. */
    void onLevel(SoundLevelEvent e) {
        double quiet = night != null ? 1 : veil;
        // what is heard up there comes from those who stand there
        boolean own = e.sound().getLocation().getPath().startsWith("night_")
                || night != null && e.sound().getY() > Night.floor();
        if (quiet > 0 && !own) e.quieter((float) (1 - 0.88 * quiet));
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (veil > 0.004) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(0xFF000000 | Tint.NIGHT_MENU_DARK.now(), (float) veil));
        if (night == null) return;
        HeroCard o = all.get(night.chosen());
        float shown = stage == Stage.NIGHT && !back ? (float) (1 - veil) : 0;
        boolean chooses = stage == Stage.NIGHT && next < 0;
        double left = until <= 0 ? -1 : Math.max(0, until - Util.getMillis() / 1000.0);
        words.render(g, o.name(), o.about(), shown, chooses, must, night.all.size() > 1, left);
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        may.clear();
        all.clear();
        finish();
        veil = 0;
        next = -1;
        look = back = false;
    }
}
