package dev.mce.client.dialogue;

import dev.mce.client.MceSounds;
import dev.mce.data.model.Gesture;
import dev.mce.runtime.dialogue.HeadMoves;
import dev.mce.runtime.net.DialoguePayloads;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** The player answers with the head (D123): the mouse turns it as always, and what it says is read from that. */
public final class HeadAnswer {
    /** How far one can turn away from a talk that is filmed. */
    private static final float LEASH = 85;

    private static final int FLASH = 16;

    /** So long the answer shines before the talk goes on. */
    private static final int PAUSE = 8;

    private final ClientDialogue client;
    private HeadMoves moves = new HeadMoves();
    DialoguePayloads.Choice choice;
    String question = "", asks = "";
    int left, age, picked = -1, flash;
    private float yaw0, pitch0;

    /** A gesture that the head makes by itself, for a key. */
    private Gesture auto;

    private double autoAt;
    private float autoYaw, autoPitch;
    /** After a filmed answer the head turns back. */
    private int back;

    private boolean filmed;

    HeadAnswer(ClientDialogue client) {
        this.client = client;
    }

    boolean on() {
        return choice != null && picked < 0;
    }

    void begin(DialoguePayloads.Choice p, String asks, String question) {
        LocalPlayer me = Minecraft.getInstance().player;
        choice = p;
        this.asks = asks;
        this.question = question;
        left = p.timeoutTicks();
        age = 0;
        picked = -1;
        back = 0;
        auto = null;
        filmed = !p.hud();
        moves = new HeadMoves();
        yaw0 = me.getYRot();
        pitch0 = me.getXRot();
    }

    /** What was done stays in view for a moment. */
    void clear() {
        if (picked < 0) choice = null;
        auto = null;
    }

    Gesture by(int i) {
        String by = choice.options().get(i).by();
        for (Gesture g : Gesture.values()) if (g.id.equals(by)) return g;
        return null;
    }

    /** 0..1: how much of an answer is done; silence is done by itself. */
    float part(int i, float partial) {
        if (i == picked) return 1;
        Gesture g = by(i);
        if (g == null || picked >= 0) return 0;
        if (g != Gesture.SILENT) return moves.part(g);
        return choice.timeoutTicks() <= 0 ? 0 : Mth.clamp(1 - (left - partial) / choice.timeoutTicks(), 0, 1);
    }

    /** How the head is turned from where it was, right and down. */
    float[] turned() {
        LocalPlayer me = Minecraft.getInstance().player;
        return new float[] {Mth.wrapDegrees(me.getYRot() - toward()), me.getXRot() - pitch0};
    }

    private float toward() {
        Minecraft mc = Minecraft.getInstance();
        Entity e = choice == null || choice.asks() < 0 ? null : mc.level.getEntity(choice.asks());
        if (e == null) return yaw0;
        return (float) Math.toDegrees(Math.atan2(mc.player.getX() - e.getX(), e.getZ() - mc.player.getZ()));
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (back > 0) back--;
        if (mc.player != null && filmed && (choice != null || back > 0) && mc.getCameraEntity() != mc.player)
            mc.player.connection.send(new ServerboundMovePlayerPacket.Rot( // the game does not tell it by itself then
                    mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround()));
        if (choice == null || mc.player == null) return;
        age++;
        if (picked >= 0) {
            if (--flash == FLASH - PAUSE)
                client.choose(choice.token(), choice.options().get(picked).index());
            if (flash <= 0) choice = null;
            return;
        }
        if (left > 0) left--;
        moves.tick(mc.player.getYRot(), mc.player.getXRot(), toward());
        List<DialoguePayloads.Option> all = choice.options();
        for (int i = 0; i < all.size(); i++)
            if (all.get(i).enabled() && by(i) != null && moves.part(by(i)) >= 1) {
                pick(i);
                return;
            }
    }

    /** A key was pressed: the head does it. */
    void play(int i) {
        if (!on() || auto != null || !choice.options().get(i).enabled()) return;
        if (by(i) == Gesture.SILENT) pick(i);
        else begin(by(i));
    }

    /** The head makes a gesture, also when the answer was clicked. */
    void begin(Gesture g) {
        if (g == Gesture.SILENT) return;
        auto = g;
        autoAt = now();
        autoYaw = autoPitch = 0;
    }

    private void pick(int i) {
        picked = i;
        flash = FLASH;
        if (filmed) back = 12;
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 0.5f);
    }

    private static double now() {
        return net.minecraft.Util.getMillis() / 50.0;
    }

    /** Once a frame: what the head does by itself. */
    void frame() {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null) return;
        if (auto != null) {
            float t = (float) (now() - autoAt), yaw = 0, pitch = 0;
            switch (auto) {
                case NOD -> pitch = 13 * Mth.sin(Mth.TWO_PI * Math.min(t, 18) / 9);
                case SHAKE -> yaw = 21 * Mth.sin(Mth.TWO_PI * Math.min(t, 22) / 11);
                default -> yaw = 75 * ease(t / 12) * (1 - ease((t - 44) / 14));
            }
            turn(me, yaw - autoYaw, pitch - autoPitch);
            autoYaw = yaw;
            autoPitch = pitch;
            if (t > 58 || auto != Gesture.AWAY && t > 22) auto = null;
            return;
        }
        if (!filmed || choice == null && back == 0) return;
        float off = Mth.wrapDegrees(me.getYRot() - toward());
        if (back > 0) turn(me, -off * 0.16f, (pitch0 - me.getXRot()) * 0.16f);
        else if (Math.abs(off) > LEASH) turn(me, Math.signum(off) * LEASH - off, 0);
    }

    private static float ease(float t) {
        float k = Mth.clamp(t, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static void turn(LocalPlayer me, float yaw, float pitch) {
        me.turn(yaw / 0.15, pitch / 0.15);
    }

    // --- in a filmed talk one stands ---

    public void onInput(MovementInputUpdateEvent e) {
        if (!on() || !filmed) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }

    public void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        if (!on() || !filmed) return;
        e.setSwingHand(false);
        e.setCanceled(true);
    }
}
