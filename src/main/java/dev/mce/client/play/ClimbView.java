package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** Climbing by hand (D84): jump at a wall and go up it while the hands hold; at the edge the player pulls up. */
final class ClimbView extends PlayView {
    private static final double UP = 0.105, DOWN = 0.14, SIDE = 0.085, REACH = 0.3;
    private static final int PULL = 14;

    private final KeyHints hints;
    private boolean can;
    private double most;
    private String only;

    private double left;
    private float shown;
    private Direction wall;
    private int pull, again, low;
    private boolean jumped;
    private String how = "off";

    ClimbView(KeyHints hints) {
        this.hints = hints;
    }

    @Override
    void on(JsonObject o) {
        boolean first = !can;
        can = true;
        most = (o.has("seconds") ? o.get("seconds").getAsDouble() : 8) * 20;
        only = o.has("only") ? o.get("only").getAsString() : null;
        left = most;
        Options k = Minecraft.getInstance().options;
        if (first)
            hints.show(
                    k.keyJump, "mce.play.climb.jump", k.keyUp, "mce.play.climb.up", k.keyShift, "mce.play.climb.off");
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        can = false;
        wall = null;
        pull = 0;
        how = "off";
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (!can) return;
        if (again > 0) again--;
        Options k = Minecraft.getInstance().options;
        boolean up = free && k.keyUp.isDown(), jump = free && k.keyJump.isDown(), press = jump && !jumped;
        jumped = jump;
        if (pull > 0) {
            pull(p);
        } else if (wall != null) {
            hold(p, free, up, press, k);
        } else {
            if (p.onGround()) left = Math.min(most, left + 3);
            Direction d = p.getDirection();
            boolean there = up
                    && again == 0
                    && !p.onGround()
                    && !p.isInWater()
                    && !p.isPassenger()
                    && !p.getAbilities().flying
                    && !p.onClimbable()
                    && left > most * 0.08;
            if (there && at(p, d, 0.9, 1.5)) wall = d;
        }
        tell(p, wall == null ? "off" : pull > 0 ? "up" : p.getDeltaMovement().lengthSqr() > 0.004 ? "climb" : "hang");
        float to = wall != null || left < most ? 1 : 0;
        shown += (to - shown) * 0.2f;
        low++;
    }

    private void tell(LocalPlayer p, String now) {
        if (now.equals(how)) return;
        how = now;
        JsonObject o = new JsonObject();
        o.addProperty("how", now);
        send("climb", o);
    }

    private void hold(LocalPlayer p, boolean free, boolean up, boolean press, Options k) {
        boolean down = free && k.keyDown.isDown(),
                leftKey = free && k.keyLeft.isDown(),
                right = free && k.keyRight.isDown();
        if (free && k.keyShift.isDown() || left <= 0 || p.onGround() && down || p.isInWater()) {
            drop(12);
            return;
        }
        if (press) {
            jump(p, down || leftKey || right ? (leftKey ? -1 : right ? 1 : 0) : 2);
            return;
        }
        boolean chest = at(p, wall, 0.9, 1.5), feet = at(p, wall, 0, 0.6);
        if (!chest) {
            if (feet && up) {
                pull = PULL;
                return;
            }
            if (!feet) {
                drop(4);
                return;
            }
        }
        double y = up ? UP : down ? -DOWN : 0;
        if (up && !at(p, wall, 1.5, 1.9) && !chest) y = 0;
        int s = (right ? 1 : 0) - (leftKey ? 1 : 0);
        Vec3 along = Vec3.atLowerCornerOf(wall.getClockWise().getNormal()).scale(s * SIDE);
        if (s != 0 && !wall(p, p.getBoundingBox().move(along.scale(3)), wall, 0.9, 1.5)) along = Vec3.ZERO;
        Vec3 to = Vec3.atLowerCornerOf(wall.getNormal()).scale(0.06);
        left -= y != 0 || s != 0 ? 1 : 0.35;
        p.setDeltaMovement(along.x + to.x, y, along.z + to.z);
    }

    /** Over the edge: up until the feet are free, then ahead. */
    private void pull(LocalPlayer p) {
        pull--;
        boolean feet = at(p, wall, 0, 0.3);
        Vec3 n = Vec3.atLowerCornerOf(wall.getNormal());
        p.setDeltaMovement(feet ? new Vec3(0, 0.2, 0) : n.scale(0.2).add(0, 0.02, 0));
        if (pull == 0 || !feet && p.onGround()) {
            pull = 0;
            drop(6);
        }
    }

    /** @param side -1, 1 to the sides, 0 away, 2 up */
    private void jump(LocalPlayer p, int side) {
        Vec3 n = Vec3.atLowerCornerOf(wall.getNormal());
        left -= most * 0.12;
        if (side == 2) {
            p.setDeltaMovement(n.scale(0.05).add(0, 0.42, 0));
            again = 7;
            wall = null;
            return;
        }
        Vec3 v = side == 0
                ? n.scale(-0.42)
                : Vec3.atLowerCornerOf(wall.getClockWise().getNormal()).scale(side * 0.34);
        p.setDeltaMovement(v.add(0, 0.42, 0));
        drop(side == 0 ? 10 : 7);
    }

    private void drop(int ticks) {
        wall = null;
        again = ticks;
    }

    private boolean at(LocalPlayer p, Direction d, double from, double to) {
        return wall(p, p.getBoundingBox(), d, from, to);
    }

    /** Something solid the author allows, before the player at this height. */
    private boolean wall(LocalPlayer p, AABB b, Direction d, double from, double to) {
        double cx = (b.minX + b.maxX) / 2, cz = (b.minZ + b.maxZ) / 2, half = 0.2;
        AABB strip = new AABB(cx - half, b.minY + from, cz - half, cx + half, b.minY + to, cz + half)
                .move(d.getStepX() * (0.1 + REACH), 0, d.getStepZ() * (0.1 + REACH));
        for (BlockPos at : BlockPos.betweenClosed(
                BlockPos.containing(strip.minX, strip.minY, strip.minZ),
                BlockPos.containing(strip.maxX, strip.maxY, strip.maxZ))) {
            var s = p.level().getBlockState(at);
            var shape = s.getCollisionShape(p.level(), at);
            if (!shape.isEmpty() && Only.is(s, only) && shape.bounds().move(at).intersects(strip)) return true;
        }
        return false;
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (wall == null) return;
        e.getInput().forwardImpulse = e.getInput().leftImpulse = 0;
        e.getInput().jumping = e.getInput().shiftKeyDown = false;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (!can || shown < 0.03f) return;
        float part = (float) Mth.clamp(left / most, 0, 1);
        float x = g.guiWidth() / 2 + 22.5f, y = (g.guiHeight() - 15) / 2 + 7.5f;
        boolean bad = part < 0.3f;
        int c = bad ? Ui.mix(Game.bad(), Game.shine(), 0.5f + 0.5f * Mth.sin((low + partial) * 0.5f)) : Game.good();
        Dots.ring(g, x, y, 7, 5, 0, 360, Ui.fade(0xFF140A18, shown * 0.7f));
        Dots.ring(g, x, y, 7, 3, 0, 360 * part, Ui.fade(c, shown));
    }
}
