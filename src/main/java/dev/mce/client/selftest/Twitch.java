package dev.mce.client.selftest;

import dev.mce.client.AnimsEvent;
import dev.mce.client.anim.ClientAnims;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Skeleton;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

/**
 * Whether bodies twitch between two steps of a script (D164): the hands, the head and the feet of everybody near, tick by tick.
 * What changes its speed by many pixels at once is told, with the time and with what the body was doing.
 */
final class Twitch {
    private static final Bone[] SEEN = {
        Bone.HEAD, Bone.RIGHT_FOREARM, Bone.LEFT_FOREARM, Bone.RIGHT_SHIN, Bone.LEFT_SHIN
    };
    private static final double NEAR = 24;
    private static final int TOLD = 14;

    private record Jerk(double much, String what) {}

    private static final class Body {
        Vector3f[] was, step;
        float yaw, turn;
        int flips, flipped = -99;
        final ArrayDeque<String> last = new ArrayDeque<>();
    }

    private final Map<LivingEntity, Body> bodies = new HashMap<>();
    private final List<Jerk> all = new ArrayList<>();
    private boolean on;
    private int tick;

    Twitch() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            if (on) look(Minecraft.getInstance());
        });
    }

    void begin() {
        bodies.clear();
        all.clear();
        tick = 0;
        on = true;
    }

    private void look(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        tick++;
        AnimsEvent ask = new AnimsEvent();
        NeoForge.EVENT_BUS.post(ask);
        ClientAnims anims = ask.anims();
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof LivingEntity who && (e instanceof NpcEntity || e == mc.player) && e.distanceTo(mc.player) < NEAR)
                look(who, anims.pose(who, 1));
        bodies.keySet().removeIf(LivingEntity::isRemoved);
    }

    private void look(LivingEntity who, BodyPose pose) {
        Body b = bodies.computeIfAbsent(who, k -> new Body());
        float yaw = who.yBodyRot, turn = net.minecraft.util.Mth.wrapDegrees(yaw - b.yaw);
        Vector3f[] now = new Vector3f[SEEN.length], step = new Vector3f[SEEN.length];
        for (int i = 0; i < SEEN.length; i++) {
            now[i] = Skeleton.of(pose, SEEN[i], new Vector3f()).tip();
            if (b.was != null) step[i] = new Vector3f(now[i]).sub(b.was[i]);
            if (b.step == null || b.was == null) continue;
            double much = step[i].distance(b.step[i]);
            if (much > 1) all.add(new Jerk(much, name(who) + " " + SEEN[i].id));
        }
        // a body that turns there and back again
        if (b.was != null && turn * b.turn < -4) {
            b.flips++;
            boolean soon = tick - b.flipped < 12;
            b.flipped = tick;
            if (soon) all.add(new Jerk(Math.abs(turn - b.turn), name(who) + " the body turns back, " + b.flips + ": " + String.join(" ", b.last) + " " + Math.round(yaw)));
        }
        b.last.add(String.format(Locale.ROOT, "%.0f(%.2f)", yaw, who.position().distanceTo(new Vec3(who.xo, who.yo, who.zo))));
        if (b.last.size() > 12) b.last.removeFirst();
        b.step = b.was == null ? null : step;
        b.turn = b.was == null ? 0 : turn;
        b.was = now;
        b.yaw = yaw;
    }

    private String name(LivingEntity who) {
        String does = who instanceof NpcEntity n && n.storyAnim() != null ? n.storyAnim().name() : "-";
        return "@" + tick + " " + who.getName().getString() + "#" + who.getId() + " " + does;
    }

    /** The largest ones, one for a body in half a second. */
    String end() {
        on = false;
        all.sort(Comparator.comparingDouble(Jerk::much).reversed());
        StringBuilder out = new StringBuilder(bodies.size() + " bodies, " + tick + " ticks");
        for (Jerk j : all.subList(0, Math.min(TOLD, all.size())))
            out.append(String.format(Locale.ROOT, "\n    %.1f %s", j.much, j.what));
        return out.toString();
    }
}
