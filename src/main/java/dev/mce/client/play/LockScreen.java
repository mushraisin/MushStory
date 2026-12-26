package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Painted;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** A pick is moved with the mouse; the lock turns the farther, the nearer the pick is to its secret place. */
final class LockScreen extends RiddleScreen {
    private final double secret = (Math.random() * 2 - 1) * 78, easy;
    private double pick;
    private float turn, before, strain;
    private boolean turns;
    private int broken = -1;

    static LockScreen of(JsonObject o) {
        int picks = o.has("picks") ? o.get("picks").getAsInt() : 3;
        if (o.has("have")) picks = Math.min(picks, o.get("have").getAsInt());
        return new LockScreen(o.has("level") ? o.get("level").getAsInt() : 2, Math.max(1, picks));
    }

    private LockScreen(int level, int picks) {
        super("lock", picks);
        easy = 13.5 - level * 2.2;
    }

    /** How far it turns with the pick here, 0 to 1. */
    private float most() {
        return (float) Mth.clamp(1 - (Math.abs(pick - secret) - easy) / 42, 0.04, 1);
    }

    @Override
    public void tick() {
        super.tick();
        before = turn;
        if (broken >= 0 && ++broken > 14) broken = -1;
        if (!plays()) {
            if (won()) turn = Math.min(1, turn + 0.2f);
            return;
        }
        if (!turns || broken >= 0) {
            turn = Math.max(0, turn - 0.14f);
            strain = Math.max(0, strain - 0.1f);
            return;
        }
        float most = most();
        turn = Math.min(most, turn + 0.07f);
        if (turn >= 1) {
            solve();
            sound(SoundEvents.IRON_DOOR_OPEN, 1.3f, 0.8f);
        } else if (turn >= most) {
            if (age % 4 == 0) sound(SoundEvents.CHAIN_STEP, 1.6f + strain * 0.4f, 0.5f);
            strain += 0.05f + (1 - most) * 0.05f;
            if (strain >= 1) snap();
        }
    }

    private void snap() {
        strain = 0;
        broken = 0;
        turns = false;
        sound(SoundEvents.ITEM_BREAK, 1.2f, 0.9f);
        JsonObject o = new JsonObject();
        o.addProperty("broke", true);
        PlayView.send("lock", o);
        miss();
    }

    @Override
    public void mouseMoved(double x, double y) {
        aim(x);
    }

    private void aim(double x) {
        if (!plays() || turns) return;
        double now = Mth.clamp((x - width / 2.0) / (Math.min(width, 520) / 2.0) * 90, -90, 90);
        if ((int) (now / 9) != (int) (pick / 9)) sound(SoundEvents.CHAIN_PLACE, 1.9f, 0.15f);
        pick = now;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        aim(x);
        turns = true;
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        turns = false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key != GLFW.GLFW_KEY_SPACE && key != GLFW.GLFW_KEY_D) return super.keyPressed(key, scan, mods);
        turns = true;
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        turns = false;
        return super.keyReleased(key, scan, mods);
    }

    /** The middle of the lock in the scene. */
    private static final int MIDDLE = 100;

    @Override
    protected void scene(Painted s, float partial) {
        float t = Mth.lerp(partial, before, turn) * 90, now = age + partial;
        float shake = strain > 0.05f && turns ? Mth.sin(now * 3) * strain * 3 : 0;
        float open = won() ? Math.min(1, (over + partial) / 8) : 0;
        s.boards("dark_oak_planks", 32);
        for (int y : new int[] {MIDDLE - 68, MIDDLE + 48})
            for (int x = -32 - (s.half / 64 + 1) * 64; x < s.half; x += 64) s.put("strap", x, y, 64, 25, 0);
        s.turned("plate", 0, MIDDLE, -64, -64, 128, 128, 0, 4);
        s.turned("barrel", 0, MIDDLE, -29, -29, 58, 58, -t - shake, 0);
        s.glow(0, MIDDLE + 3, 26, 26, 0xFFD080, open);
        s.turned("wrench", 0, MIDDLE, -3, 7, 74, 26, -t - shake, 3);
        float side = (float) pick + shake;
        if (broken < 0) s.turned("pick", 0, MIDDLE, -6, -77, 13, 84, side, 5);
        else { // the end stays in the lock and the rest falls
            float fall = broken + partial;
            s.turned("pick_end", 0, MIDDLE, -6, -21, 13, 28, side, 2);
            s.turned("pick_top", fall * 1.5f, MIDDLE + fall * fall * 0.9f, -6, -77, 13, 56, side + fall * 5, 5);
        }
        s.dark(-26, 66, Painted.fire(now, 0) * (1 - open * 0.35f));
        s.glow(0, MIDDLE, 95, 95, 0xFFD080, open * 0.45f);
    }
}
