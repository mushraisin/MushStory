package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A hook on a rope (D84): pulls the player to where it has caught, or lets them swing. */
final class HookView extends PlayView {
    private static final double FAST = 0.95, HANDS = 1.9;

    private final KeyMapping key;
    private final KeyHints hints;
    private boolean can, pull;
    private double length;
    private String only;
    private ResourceLocation item;

    private Vec3 aim, to;
    private double rope;
    private int fly, stuck, again, over;
    private Vec3 onto;
    private boolean jumped;
    private float shown;

    HookView(KeyMapping key, KeyHints hints) {
        this.key = key;
        this.hints = hints;
    }

    @Override
    void on(JsonObject o) {
        boolean first = !can;
        can = true;
        length = o.has("length") ? o.get("length").getAsDouble() : 20;
        pull = !o.has("pull") || o.get("pull").getAsBoolean();
        only = o.has("only") ? o.get("only").getAsString() : null;
        item = o.has("item") ? ResourceLocation.tryParse(o.get("item").getAsString()) : null;
        if (first)
            hints.show(
                    key,
                    pull ? "mce.play.hook.pull" : "mce.play.hook.swing",
                    Minecraft.getInstance().options.keyJump,
                    "mce.play.hook.off");
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        can = false;
        over = 0;
        aim = to = null;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (!can) return;
        if (again > 0) again--;
        boolean press = false;
        while (key.consumeClick()) press = true;
        boolean has = item == null
                || p.getInventory()
                        .contains(
                                s -> BuiltInRegistries.ITEM.getKey(s.getItem()).equals(item));
        aim = free && has && to == null && !p.isPassenger() ? aim(p) : null;
        shown += ((aim != null ? 1 : 0) - shown) * 0.35f;
        Options k = Minecraft.getInstance().options;
        boolean jump = free && k.keyJump.isDown(), hop = jump && !jumped;
        jumped = jump;
        if (over > 0) {
            over(p);
            return;
        }
        if (to != null) {
            if (press || hop || p.isDeadOrDying() || p.isPassenger()) let(p, hop);
            else if (fly > 0) fly--;
            else if (pull) pull(p);
            else swing(p, free && k.keyUp.isDown());
            return;
        }
        if (!press || aim == null || again > 0) return;
        to = aim;
        double far = to.distanceTo(p.getEyePosition());
        fly = (int) Math.ceil(far / 5);
        rope = Math.max(2.5, far * 0.88);
        stuck = 0;
        JsonObject o = new JsonObject();
        o.add("to", json(to));
        send("hook", o);
    }

    private Vec3 aim(LocalPlayer p) {
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = p.level()
                .clip(new ClipContext(
                        eye,
                        eye.add(p.getLookAngle().scale(length)),
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        p));
        if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(eye) < 3) return null;
        return Only.is(p.level().getBlockState(hit.getBlockPos()), only) ? hit.getLocation() : null;
    }

    private void let(LocalPlayer p, boolean hop) {
        to = null;
        again = 6;
        if (hop) p.setDeltaMovement(p.getDeltaMovement().add(0, 0.36, 0));
        send("hook", new JsonObject());
    }

    private void pull(LocalPlayer p) {
        Vec3 way = to.subtract(p.position().add(0, HANDS - 0.6, 0));
        double far = way.length(), was = p.getDeltaMovement().length();
        stuck = was < 0.12 ? stuck + 1 : 0;
        if (far < 1.3 || stuck > 6) {
            Vec3 on = to.add(way.multiply(1, 0, 1).normalize().scale(0.3));
            onto = new Vec3(on.x, Math.floor(to.y + 0.01) + 1, on.z);
            over = far < 3.2 ? 16 : 0;
            let(p, false);
            return;
        }
        double fast = Math.min(FAST, 0.35 + far * 0.09);
        Vec3 v = p.getDeltaMovement().lerp(way.scale(fast / far), 0.45);
        p.setDeltaMovement(v.x, v.y + 0.03, v.z);
        p.setSprinting(false);
    }

    /** Up and onto the block it has caught. */
    private void over(LocalPlayer p) {
        over--;
        Vec3 ahead = onto.subtract(p.position()).multiply(1, 0, 1);
        if (p.getY() < onto.y - 0.02)
            p.setDeltaMovement(ahead.x * 0.05, Math.min(0.34, onto.y - p.getY() + 0.1), ahead.z * 0.05);
        else {
            p.setDeltaMovement(ahead.normalize().scale(0.24));
            if (p.onGround()) over = 0;
        }
    }

    /** A rope does not get longer: what would tear it goes round instead. */
    private void swing(LocalPlayer p, boolean push) {
        Vec3 v = p.getDeltaMovement();
        v = new Vec3(v.x * 1.09, v.y, v.z * 1.09); // the air of the game is too thick for a rope
        if (push && !p.onGround()) {
            Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot());
            v = v.add(ahead.scale(0.022));
        }
        Vec3 hands = p.position().add(0, HANDS, 0), way = to.subtract(hands.add(v));
        double far = way.length();
        if (far > rope) {
            Vec3 in = way.scale(1 / far);
            double away = -v.dot(in);
            if (away > 0) v = v.add(in.scale(away));
            v = v.add(in.scale(Math.min(0.5, (far - rope) * 0.5)));
        }
        double fast = v.length();
        if (fast > 1.5) v = v.scale(1.5 / fast);
        p.setDeltaMovement(v);
        if (p.onGround() && rope > 3) rope -= 0.12;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (!can || shown < 0.05f) return;
        // the crosshair is 15 wide and has its middle dot here
        int x = (g.guiWidth() - 15) / 2 + 7, y = (g.guiHeight() - 15) / 2 + 7, r = 8 + Math.round(4 * (1 - shown));
        Dots.corners(g, x, y, r, Game.shine(), shown);
    }
}
