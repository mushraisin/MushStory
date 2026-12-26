package dev.mce.client.anim;

import dev.mce.data.model.Contact;
import dev.mce.data.model.Together;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.timeline.SceneTimeline.Touching;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Players and characters that do something together, as this client sees them (D30). */
final class ClientPairs {
    private static final V3 HERE = new V3(0, 0, 0);

    /** {@code since}: the client tick it began at. */
    private record Pair(Player player, NpcEntity npc, Together how, long since) {}

    private Map<LivingEntity, Pair> pairs = Map.of();

    void tick(Iterable<? extends net.minecraft.world.entity.Entity> all, long now) {
        Map<LivingEntity, Pair> next = new IdentityHashMap<>();
        for (var e : all) {
            if (!(e instanceof NpcEntity npc)) continue;
            NpcEntity.PairWith with = npc.pair().orElse(null);
            if (with == null || !(npc.level().getEntity(with.player()) instanceof Player p)) continue;
            Pair old = pairs.get(npc);
            Pair pair =
                    old != null && old.how == with.how() && old.player == p ? old : new Pair(p, npc, with.how(), now);
            next.put(npc, pair);
            next.put(p, pair);
            npc.followPair(p);
        }
        pairs = next;
    }

    /**
     * Joins the two bodies.
     *
     * @param pose what the body does by itself
     * @param partner gives the own pose of the other one
     * @param play adds an animation to a pose: its name, then how long it runs
     */
    void join(LivingEntity who, BodyPose pose, float partial, long now, Own partner, Play play) {
        Pair p = pairs.get(who);
        if (p == null || !(Minecraft.getInstance().level == p.npc.level())) return;
        boolean isNpc = who == p.npc;
        double age = now + partial - p.since;
        BodyPose npc = isNpc ? pose : partner.pose(p.npc, partial);
        BodyPose player = isNpc ? partner.pose(p.player, partial) : pose;
        String base = "mce:" + names(p.how);
        if (!base.equals("mce:")) {
            play.add(npc, base + "_npc", age);
            play.add(player, base + "_player", age);
        }
        float weight = (float) Mth.clamp((age - 2) / 6, 0, 1);
        if (!p.how.lasts()) weight *= (float) Mth.clamp((p.how.ticks - age) / 8, 0, 1);
        if ((p.how == Together.SUPPORT || p.how == Together.BACK) && eyes(p))
            return; // the arm round the neck would be all one sees
        if (weight <= 0 || p.how == Together.HAND && p.npc.distanceToSqr(p.player) > 1.5 * 1.5) return;
        Map<String, Touches.Body> bodies = new HashMap<>();
        bodies.put("npc", body(p.npc, npc, partial, p.player));
        bodies.put("player", body(p.player, player, partial, p.player));
        Touches.apply(touches(p.how, weight), bodies);
    }

    /** The viewer is the one who does it and sees it through their own eyes. */
    private static boolean eyes(Pair p) {
        Minecraft mc = Minecraft.getInstance();
        return mc.getCameraEntity() == p.player && mc.options.getCameraType().isFirstPerson();
    }

    /** One who leans on the viewer is drawn a little aside, or their head would be in the camera. */
    Vec3 aside(NpcEntity npc) {
        Pair p = pairs.get(npc);
        if (p == null || p.how != Together.SUPPORT || !eyes(p)) return Vec3.ZERO;
        double a = Math.toRadians(npc.yBodyRot);
        return new Vec3(Math.cos(a) * 0.3 - Math.sin(a) * 0.12, 0, Math.sin(a) * 0.3 + Math.cos(a) * 0.12);
    }

    interface Own {
        BodyPose pose(LivingEntity who, float partial);
    }

    interface Play {
        void add(BodyPose out, String anim, double age);
    }

    private static String names(Together how) {
        return switch (how) {
            case SUPPORT, CARRY, BACK, HUG, GIVE -> how.id;
            case TAKE -> "give";
            default -> "";
        };
    }

    private static Touches.Body body(LivingEntity e, BodyPose pose, float partial, Player from) {
        var at = e.getPosition(partial).subtract(from.getPosition(partial));
        float yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), head = Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot);
        // scene space counts from the side of the game's forward
        return new Touches.Body(
                new V3(at.x, at.y, at.z), yaw + 90, e.getViewXRot(partial), Mth.wrapDegrees(head - yaw), pose);
    }

    private static List<Touching> touches(Together how, float w) {
        return switch (how) {
            case HAND -> List.of(touch("npc", Contact.Hand.RIGHT, "player", Contact.LEFT_HAND, true, HERE, w));
            case SUPPORT ->
                List.of(
                        touch(
                                "npc",
                                Contact.Hand.RIGHT,
                                "player",
                                Contact.RIGHT_SHOULDER,
                                false,
                                new V3(0.02, 0.06, -0.08),
                                w),
                        touch("player", Contact.Hand.LEFT, "npc", Contact.BACK, false, new V3(0, -0.12, 0), w));
            case BACK ->
                List.of(
                        touch("npc", Contact.Hand.RIGHT, "player", Contact.CHEST, false, new V3(0.05, 0.08, 0.1), w),
                        touch("npc", Contact.Hand.LEFT, "player", Contact.CHEST, false, new V3(0.05, 0.08, -0.1), w));
            case HUG -> List.of(touch("npc", Contact.Hand.BOTH, "player", Contact.BACK, true, HERE, w));
            case SHAKE -> List.of(touch("npc", Contact.Hand.RIGHT, "player", Contact.RIGHT_HAND, true, HERE, w));
            case GIVE, TAKE ->
                List.of(touch("npc", Contact.Hand.RIGHT, "player", Contact.RIGHT_HAND, true, new V3(0, -0.06, 0), w));
            default -> List.of();
        };
    }

    private static Touching touch(
            String who, Contact.Hand hand, String to, Contact at, boolean mutual, V3 offset, float weight) {
        return new Touching(
                new TrackKey.Touch(0, who, hand, Optional.of(to), at, Optional.empty(), offset, mutual, 1, 0), weight);
    }

    void clear() {
        pairs = Map.of();
    }
}
