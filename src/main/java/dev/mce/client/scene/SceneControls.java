package dev.mce.client.scene;

import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Projection;
import dev.mce.data.model.Control;
import dev.mce.data.model.Lean;
import dev.mce.data.model.Target;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.timeline.SceneExtras;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The player's hand in a scene (D27): tells the server which keys of the running control go down
 * and up, and turns the camera a little with the mouse where the scene allows it.
 */
final class SceneControls {
    private final boolean[] down = new boolean[4];
    private int control = -1;
    private int instance;
    private float yaw, pitch;

    // the choice with a cursor (D36)
    /** Something that happens now, {@code weight} of the way. */
    record Leaning(Lean lean, float weight) {}

    private final StoryLocale locale;
    private final Projection screen;
    private final BiFunction<ScenePlayback, Target, Optional<V3>> places;
    private float[] near = {}, weight = {}, before = {};
    private TrackKey.Control leaning;
    private ScenePlayback playing;
    private AnswerCards shown;

    SceneControls(StoryLocale locale, Projection screen, BiFunction<ScenePlayback, Target, Optional<V3>> places) {
        this.locale = locale;
        this.screen = screen;
        this.places = places;
    }

    /** How near the cursor is to each answer, 0..1. */
    void near(float[] now) {
        near = now;
    }

    float weight(int answer, float partial) {
        return answer < weight.length ? Mth.lerp(partial, before[answer], weight[answer]) : 0;
    }

    private AnswerCards cards(ScenePlayback s, TrackKey.Control c) {
        return new AnswerCards(s, c, this, locale, screen);
    }

    /** The answers over the picture of the editor, where the mouse is free anyway. */
    void preview(ScenePlayback s, GuiGraphics g) {
        TrackKey.Control c = s.waiting().orElse(null);
        if (c == null) return;
        if (shown == null || shown.scene != s || shown.choice != c) shown = cards(s, c);
        Minecraft mc = Minecraft.getInstance();
        double scale = mc.getWindow().getGuiScale();
        shown.render(g, mc.mouseHandler.xpos() / scale, mc.mouseHandler.ypos() / scale);
    }

    Optional<V3> spot(ScenePlayback s, Target t) {
        return places.apply(s, t);
    }

    boolean plays(ScenePlayback s) {
        return playing == s;
    }

    void answer(ScenePlayback s, int key) {
        send(s, key, true);
    }

    private static boolean cursor(TrackKey.Control c) {
        return c.cursor() && c.mode() == Control.Mode.CHOOSE;
    }

    /** Bodies and things follow the cursor softly, and let go softly after the answer. */
    private void follow(Optional<TrackKey.Control> c) {
        if (c.filter(SceneControls::cursor).isPresent() && c.get() != leaning) {
            leaning = c.get();
            weight = new float[leaning.inputs().size()];
            near = new float[weight.length];
        }
        before = weight.clone();
        if (leaning == null) return;
        boolean asked = c.isPresent() && c.get() == leaning, rest = true;
        for (int i = 0; i < weight.length; i++) {
            weight[i] += ((asked && i < near.length ? near[i] : 0) - weight[i]) * 0.22f;
            rest &= weight[i] < 0.004f;
        }
        if (!asked && rest) leaning = null;
    }

    List<Leaning> leans(ScenePlayback s, float partial) {
        if (s.pointed >= 0) {
            return s.waiting()
                    .filter(c -> s.pointed < c.inputs().size())
                    .map(c -> c.inputs().get(s.pointed).hover().stream()
                            .map(l -> new Leaning(l, 1))
                            .toList())
                    .orElse(List.of());
        }
        if (leaning == null || s != playing) return List.of();
        List<Leaning> out = new ArrayList<>();
        for (int i = 0; i < weight.length; i++) {
            float w = weight(i, partial);
            if (w < 0.004f) continue;
            for (Lean l : leaning.inputs().get(i).hover()) out.add(new Leaning(l, w * w * (3 - 2 * w)));
        }
        return out;
    }

    /** The key of the player's own settings behind an action. */
    static KeyMapping mapping(Control.Key key) {
        Options o = Minecraft.getInstance().options;
        return switch (key) {
            case FORWARD -> o.keyUp;
            case BACK -> o.keyDown;
            case LEFT -> o.keyLeft;
            case RIGHT -> o.keyRight;
            case JUMP -> o.keyJump;
            case SNEAK -> o.keyShift;
            case SPRINT -> o.keySprint;
            case USE -> o.keyUse;
            case ATTACK -> o.keyAttack;
            case DROP -> o.keyDrop;
            case INVENTORY -> o.keyInventory;
            case SWAP -> o.keySwapOffhand;
            case ONE -> o.keyHotbarSlots[0];
            case TWO -> o.keyHotbarSlots[1];
            case THREE -> o.keyHotbarSlots[2];
            case FOUR -> o.keyHotbarSlots[3];
        };
    }

    boolean held(int key) {
        return key >= 0 && key < down.length && down[key];
    }

    /** Once a tick, before the scene swallows the keys. */
    void tick(ScenePlayback s) {
        Optional<TrackKey.Control> c = s.waiting();
        if (playing != s) {
            leaning = null;
            if (s.instance >= 0) dev.mce.client.ui.Aside.close(Minecraft.getInstance());
        }
        playing = s;
        follow(c);
        if (c.isEmpty() || control != s.control || instance != s.instance) {
            java.util.Arrays.fill(down, false);
            control = s.control;
            instance = s.instance;
            // a key already held down counts for "hold", but is no answer to a question
            if (c.isPresent()) for (Control.Input in : c.get().inputs()) drain(mapping(in.key()));
            if (c.isEmpty() || c.get().mode() != Control.Mode.HOLD) return;
        }
        if (cursor(c.get())) {
            Minecraft mc = Minecraft.getInstance();
            if (s.instance >= 0 && mc.screen == null && !s.paused)
                mc.setScreen(new ChoiceScreen(cards(s, c.get()), this));
            return;
        }
        for (int i = 0; i < Math.min(down.length, c.get().inputs().size()); i++) {
            KeyMapping k = mapping(c.get().inputs().get(i).key());
            boolean now = k.isDown();
            if (c.get().mode() == Control.Mode.HOLD) {
                if (now != down[i]) send(s, i, now);
            } else {
                int clicks = drain(k);
                for (int n = 0; n < clicks; n++) send(s, i, true);
                if (clicks == 0 && down[i] && !now) send(s, i, false);
            }
            down[i] = now;
        }
    }

    private static int drain(KeyMapping k) {
        int n = 0;
        while (k.consumeClick()) n++;
        return n;
    }

    private void send(ScenePlayback s, int key, boolean pressed) {
        PacketDistributor.sendToServer(new ScenePayloads.Press(s.instance, s.control, key, pressed));
    }

    /** Takes the turn of the mouse since the last frame. */
    void turn(Optional<SceneExtras.Looking> look, float dYaw, float dPitch) {
        if (look.isEmpty()) {
            yaw = pitch = 0;
            return;
        }
        TrackKey.Look l = look.get().look();
        yaw = Mth.clamp(yaw + dYaw, -l.yaw(), l.yaw());
        pitch = Mth.clamp(pitch + dPitch, -l.pitch(), l.pitch());
    }

    float yaw(double weight) {
        return (float) (yaw * weight);
    }

    float pitch(double weight) {
        return (float) (pitch * weight);
    }
}
