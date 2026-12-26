package dev.mce.runtime.npc;

import dev.mce.data.model.Together;
import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Where a character is while it does something together with a player (D30). Both sides work it out
 * from the player they see, so nothing lags behind and hands stay in hands.
 */
public final class PairPlace {
    /** How far apart two stand who hand something over. */
    private static final double ARMS = 1.5;
    /** Ticks to come close. */
    private static final int JOIN = 8;

    private PairPlace() {}

    /** "how|player entity id", or empty for nobody. */
    static Optional<NpcEntity.PairWith> read(String s) {
        int bar = s.indexOf('|');
        if (bar < 0) return Optional.empty();
        Together how = Together.valueOf(s.substring(0, bar));
        return Optional.of(new NpcEntity.PairWith(how, Integer.parseInt(s.substring(bar + 1))));
    }

    /** The character takes its place at the player for this tick. */
    static void follow(NpcEntity npc, Player with, Together how, int age) {
        Vec3 was = npc.position();
        Place to = next(how, with.position(), with.yBodyRot, new Place(was, npc.yBodyRot), age);
        npc.setPos(to.pos());
        npc.setDeltaMovement(Vec3.ZERO);
        npc.resetFallDistance();
        npc.setYBodyRot(to.yaw());
        npc.setYRot(to.yaw());
        npc.setXRot(0);
        if (how.lasts()) npc.setYHeadRot(to.yaw());
        boolean feet = how != Together.CARRY && how != Together.BACK;
        double moved = Math.hypot(to.pos().x - was.x, to.pos().z - was.z);
        npc.walkAnimation.update(feet ? (float) Math.min(moved * 4, 1) : 0, 0.4f);
    }

    public record Place(Vec3 pos, float yaw) {}

    /**
     * @param feet where the player stands
     * @param yaw how the body of the player is turned, game degrees
     * @param now where the character is
     * @param age ticks since it began
     */
    public static Place next(Together how, Vec3 feet, float yaw, Place now, int age) {
        double a = Math.toRadians(yaw);
        Vec3 front = new Vec3(-Math.sin(a), 0, Math.cos(a)), right = new Vec3(-Math.cos(a), 0, -Math.sin(a));
        Vec3 spot = feet;
        float turn = yaw;
        switch (how) {
            case HAND -> spot = feet.add(right.scale(-0.72)).add(front.scale(-0.12));
            case SUPPORT -> spot = feet.add(right.scale(-0.47)).add(front.scale(-0.04));
            case CARRY -> {
                spot = feet.add(front.scale(0.5)).add(right.scale(0.1)).add(0, 1.0, 0);
                turn = yaw + 90;
            }
            case BACK -> spot = feet.add(front.scale(-0.34)).add(0, 0.52, 0);
            case HUG -> {
                spot = feet.add(front.scale(0.44)).add(right.scale(0.28)); // heads go side by side
                turn = yaw + 180;
            }
            case SHAKE -> {
                spot = feet.add(front.scale(1.0));
                turn = yaw + 180;
            }
            case GIVE, TAKE -> {
                // from where they stand, an arm of each apart
                Vec3 way = new Vec3(now.pos().x - feet.x, 0, now.pos().z - feet.z);
                if (way.lengthSqr() < 0.01) way = front;
                spot = feet.add(way.normalize().scale(ARMS));
                turn = (float) Math.toDegrees(Math.atan2(way.x, -way.z));
            }
            case APART -> {
                return now;
            }
        }
        float near = Mth.clamp((age + 1f) / JOIN, 0, 1);
        if (near < 1) {
            double part = 1.0 / (JOIN - age);
            return new Place(now.pos().lerp(spot, part), Mth.rotLerp((float) part, now.yaw(), turn));
        }
        if (how != Together.HAND) return new Place(spot, turn);
        // a hand lets one fall back a little and turn on one's own
        Vec3 pos = now.pos().lerp(spot, 0.4);
        Vec3 arm = new Vec3(pos.x - feet.x, 0, pos.z - feet.z);
        double far = arm.length();
        if (far > 0.95) pos = new Vec3(feet.x + arm.x / far * 0.95, pos.y, feet.z + arm.z / far * 0.95);
        if (far < 0.5) pos = pos.add(arm.scale(far < 0.01 ? 0 : 0.5 / far - 1));
        return new Place(new Vec3(pos.x, feet.y, pos.z), Mth.rotLerp(0.25f, now.yaw(), turn));
    }
}
